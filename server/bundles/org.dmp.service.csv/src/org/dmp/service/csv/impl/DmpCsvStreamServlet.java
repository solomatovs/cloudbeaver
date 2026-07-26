/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.cloudbeaver.DBWConstants;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.server.CBConstants;
import io.cloudbeaver.server.WebAppUtils;
import io.cloudbeaver.server.WebApplication;
import io.cloudbeaver.service.WebServiceServletBase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.dmp.data.transfer.csv.DmpCsvAnalyzeException;
import org.dmp.data.transfer.csv.DmpCsvAnalyzer;
import org.dmp.data.transfer.csv.DmpCsvAnalyzerSetting;
import org.dmp.data.transfer.csv.DmpFdCopy;
import org.dmp.data.transfer.csv.DmpPgCopyWithModel;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;
import org.jkiss.utils.HttpConstants;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Streaming CSV import without a single intermediate copy of the file.
 *
 * <p>Two endpoints, because nginx (and reverse proxies in general) do not
 * support full-duplex proxying: as soon as the upstream starts answering, the
 * proxy stops forwarding the request body. So the upload request stays silent
 * until everything is done, and the detected settings are picked up by a
 * separate long-poll request.
 *
 * <ul>
 *   <li><b>POST /api/dmp-csv/?uploadId=…</b> — the raw file is the request body
 *       (no multipart: Jetty would spool it to disk first). Only the sample is
 *       copied into memory and analyzed; the rest of the body stays unread in
 *       the socket. The thread parks until the user confirms, then the same
 *       body — memory buffer first, then the socket — goes straight into
 *       COPY ... FROM STDIN. The response is written only at the very end.</li>
 *   <li><b>GET /api/dmp-csv/settings?uploadId=…</b> — long-poll that returns the
 *       detected settings as soon as the sample has been analyzed.</li>
 * </ul>
 *
 * This mirrors the python MemFD pipeline: sample in memory, source fd untouched
 * until the settings are known.
 */
public class DmpCsvStreamServlet extends WebServiceServletBase {

    private static final Log log = Log.getLog(DmpCsvStreamServlet.class);

    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final long DECISION_TIMEOUT_MINUTES = 60;
    private static final long ANALYSIS_TIMEOUT_SECONDS = 300;

    public DmpCsvStreamServlet(WebApplication application) {
        super(application);
    }

    @Override
    protected void processServiceRequest(
        WebSession session,
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException, DBWebException {
        if (!session.isAuthorizedInSecurityManager()) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Import for users only");
            return;
        }
        if (DBWorkbench.isDistributed() && !session.hasPermission(DBWConstants.PERMISSION_SQL_RESULT_UPDATE)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Permission denied");
            return;
        }
        if (importDisabled(session)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Import is not allowed for this user");
            return;
        }

        String path = CommonUtils.notEmpty(request.getPathInfo());
        if (path.startsWith("/settings")) {
            handleSettings(session, request, response);
        } else if ("POST".equalsIgnoreCase(request.getMethod())) {
            handleUpload(session, request, response);
        } else {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        }
    }

    /**
     * Long-poll: waits until the upload thread has analyzed its sample.
     */
    private void handleSettings(WebSession session, HttpServletRequest request, HttpServletResponse response)
        throws IOException, DBWebException {
        DmpCsvStreamRegistry.Upload upload =
            DmpCsvStreamRegistry.acquire(session, request.getParameter("uploadId"));
        try {
            Map<String, Object> analysis = upload.analysis().get(ANALYSIS_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            writeJson(response, HttpServletResponse.SC_OK, analysis);
        } catch (TimeoutException e) {
            writeJson(response, HttpServletResponse.SC_GATEWAY_TIMEOUT,
                errorPayload(upload.getId(), "Timed out waiting for the file to be analyzed"));
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            writeJson(response, HttpServletResponse.SC_BAD_REQUEST,
                errorPayload(upload.getId(), CommonUtils.notEmpty(cause.getMessage())));
        }
    }

    /**
     * The upload itself: analyze the sample, park, then stream the whole body
     * into COPY. Nothing is written to the response until the import is over —
     * otherwise the proxy would stop forwarding the body.
     */
    private void handleUpload(WebSession session, HttpServletRequest request, HttpServletResponse response)
        throws IOException, DBWebException {
        DmpCsvAnalyzerSetting setting = buildSetting(request);
        DmpCsvStreamRegistry.Upload upload =
            DmpCsvStreamRegistry.acquire(session, request.getParameter("uploadId"));

        try {
            InputStream body = request.getInputStream();
            ByteArrayOutputStream memBuffer = new ByteArrayOutputStream();

            DmpCsvAnalyzer analyzer = new DmpCsvAnalyzer(setting, setting.createTypeDetector());
            DmpPgCopyWithModel model;
            try {
                model = analyzer.analyze(body, memBuffer);
            } catch (DmpCsvAnalyzeException | RuntimeException e) {
                upload.analysis().completeExceptionally(e);
                writeJson(response, HttpServletResponse.SC_BAD_REQUEST,
                    errorPayload(upload.getId(), CommonUtils.notEmpty(e.getMessage())));
                return;
            }

            // the target provider changes what the dialog shows: clickhouse gets
            // clickhouse column types and a clickhouse CREATE TABLE template
            String provider = request.getParameter("provider");
            Map<String, Object> settingsMap = model.toMap();
            if (DmpCsvClickHouseTarget.PROVIDER_ID.equals(provider) && model.getColumns() != null) {
                settingsMap.put("columns", DmpCsvClickHouseTypes.mapColumns(model.getColumns()));
            }

            Map<String, Object> analysis = new LinkedHashMap<>();
            analysis.put("event", "analyzed");
            analysis.put("uploadId", upload.getId());
            analysis.put("settings", settingsMap);
            analysis.put("headers", analyzer.getHeaders());
            analysis.put("ddlTemplate", DmpCsvStreamImport.defaultDdlTemplate(provider));
            // hands the settings over to the waiting GET; the body is still untouched
            upload.analysis().complete(analysis);

            DmpCsvStreamRegistry.Decision decision;
            try {
                decision = upload.decision().get(DECISION_TIMEOUT_MINUTES, TimeUnit.MINUTES);
            } catch (Exception e) {
                Throwable cause = e instanceof TimeoutException
                    ? new DBWebException("Import confirmation timed out")
                    : e;
                upload.result().completeExceptionally(cause);
                writeJson(response, HttpServletResponse.SC_BAD_REQUEST,
                    errorPayload(upload.getId(), CommonUtils.notEmpty(cause.getMessage())));
                return;
            }

            try {
                // memory buffer + the untouched remainder of the socket, straight into COPY
                InputStream fullStream = DmpFdCopy.resumeStream(memBuffer, body);
                String result = DmpCsvStreamImport.run(session, decision, fullStream);
                upload.result().complete(result);

                Map<String, Object> done = new LinkedHashMap<>();
                done.put("event", "done");
                done.put("uploadId", upload.getId());
                done.put("result", result);
                writeJson(response, HttpServletResponse.SC_OK, done);
            } catch (Throwable e) {
                log.error("DMP CSV streamed import failed", e);
                upload.result().completeExceptionally(e);
                writeJson(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    errorPayload(upload.getId(), CommonUtils.notEmpty(e.getMessage())));
            }
        } finally {
            DmpCsvStreamRegistry.unregister(upload.getId());
            if (!upload.result().isDone()) {
                upload.result().completeExceptionally(new DBWebException("Upload connection closed"));
            }
        }
    }

    private static Map<String, Object> errorPayload(String uploadId, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", "error");
        payload.put("uploadId", uploadId);
        payload.put("message", message);
        return payload;
    }

    private static void writeJson(HttpServletResponse response, int status, Map<String, Object> payload)
        throws IOException {
        response.setStatus(status);
        response.setContentType(HttpConstants.CONTENT_TYPE_JSON);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(GSON.toJson(payload));
        response.getWriter().flush();
    }

    private DmpCsvAnalyzerSetting buildSetting(HttpServletRequest request) {
        DmpCsvAnalyzerSetting setting = DmpCsvAnalyzerSetting.defaultSetting();
        String encoding = request.getParameter("encoding");
        if (!CommonUtils.isEmpty(encoding)) {
            setting.encoding = encoding;
        }
        int sampleBytes = CommonUtils.toInt(request.getParameter("sampleBytes"), 0);
        if (sampleBytes > 0) {
            setting.sampleBytes = sampleBytes;
        }
        // importing into an existing table maps by name — the header must stay
        // exactly as written in the file (no transliteration/snake_case)
        if (CommonUtils.toBoolean(request.getParameter("rawHeaders"))) {
            setting.header.translit = false;
            setting.header.snakeCase = false;
        }
        String firstRow = request.getParameter("firstRow");
        if (!CommonUtils.isEmpty(firstRow)) {
            setting.header.firstRow = "auto".equalsIgnoreCase(firstRow) ? null : CommonUtils.toBoolean(firstRow);
        }
        return setting;
    }

    private boolean importDisabled(WebSession session) {
        if (WebAppUtils.getWebApplication().isCommunity()) {
            Map<String, Object> productSettings =
                WebAppUtils.getWebApplication().getServerConfiguration().getProductSettings();
            return JSONUtils.getBoolean(productSettings, CBConstants.PREF_DATA_EDITOR_IMPORT_DISABLED_OLD, false);
        }
        return !session.hasGlobalPermission(DBWConstants.GLOBAL_PERMISSION_DATA_EDITOR_IMPORT);
    }
}
