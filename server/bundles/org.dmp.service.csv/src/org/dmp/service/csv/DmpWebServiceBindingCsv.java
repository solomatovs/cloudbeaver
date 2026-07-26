/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv;

import io.cloudbeaver.server.CBApplication;
import io.cloudbeaver.service.DBWBindingContext;
import io.cloudbeaver.service.DBWServiceBindingServlet;
import io.cloudbeaver.service.DBWServletContext;
import io.cloudbeaver.service.WebServiceBindingBase;
import org.dmp.service.csv.impl.DmpCsvStreamServlet;
import org.dmp.service.csv.impl.DmpWebServiceCsv;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;

/**
 * GraphQL + servlet wiring for the DMP CSV import service.
 */
public class DmpWebServiceBindingCsv extends WebServiceBindingBase<DBWServiceDmpCsv>
    implements DBWServiceBindingServlet<CBApplication<?>> {

    public DmpWebServiceBindingCsv() {
        super(DBWServiceDmpCsv.class, new DmpWebServiceCsv(), "schema/service.dmp.csv.graphqls");
    }

    @Override
    public void bindWiring(DBWBindingContext model) {
        model.getMutationType().dataFetcher("dmpCsvImport", env -> getService(env).asyncImport(
            getWebSession(env),
            getArgumentVal(env, "projectId"),
            getArgumentVal(env, "connectionId"),
            getArgumentVal(env, "uploadId"),
            getArgumentVal(env, "settings"),
            getArgument(env, "contextId"),
            getArgument(env, "resultsId"),
            getArgument(env, "schemaNodePath"),
            getArgument(env, "tableName"),
            getArgument(env, "ddlTemplate")
        ));
    }

    @Override
    public void addServlets(@NotNull CBApplication<?> application, @NotNull DBWServletContext servletContext)
        throws DBException {
        if (!application.isMultiuser()) {
            return;
        }
        servletContext.addServlet(
            "dmpCsvUpload",
            new DmpCsvStreamServlet(application),
            application.getServicesURI() + "dmp-csv/*"
        );
    }
}
