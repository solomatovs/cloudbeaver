package org.dmp.ai.engine;

import java.util.regex.Pattern;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;

public final class AIConstantsPro {
   public static final String ENABLE_AI_SUGGESTION = "ai.enableSuggestion";
   public static final String AI_SEND_PREVIOUS_ANSWERS = "ai.sendPreviousAnswers";
   public static final String AI_FORMAT_QUERY = "ai.formatSqlQuery";
   public static final String AI_SAMPLE_ROWS_COUNT = "ai.sampleRowsCount";
   public static final String AI_MAX_SAMPLE_ROWS_COUNT = "ai.maxSampleRowsCount";
   public static final String AI_USE_STREAM_MODE = "ai.streamMode";
   public static final int DEFAULT_SAMPLE_DATA_ROW_COUNT = 10;
   public static final int DEFAULT_MAX_SAMPLE_ROWS_COUNT = 200;
   public static final String AI_CHAT_SHOW_MESSAGE_TIME = "ai.chat.show.message.time";
   public static final String AI_CHAT_SHOW_TIME_SPENT = "ai.chat.show.time.spent";
   public static final String AI_CHAT_SHOW_TOKENS_SPENT = "ai.chat.show.tokens.spent";
   public static final String AI_CHAT_SHOW_TOTAL_TOKENS_SPENT = "ai.chat.show.total.tokens.spent";
   public static final String AI_TRANSCRIPT_SILENCE_THRESHOLD = "ai.transcript.silence.threshold";
   public static final String AI_TRANSCRIPT_SILENCE_TIMEOUT = "ai.transcript.silence.timeout";
   public static final String AI_TRANSCRIPT_AUDIO_DURATION = "ai.transcript.audio.duration";
   public static final double DEFAULT_AI_TRANSCRIPT_SILENCE_THRESHOLD = 0.3;
   public static final int DEFAULT_AI_TRANSCRIPT_SILENCE_TIMEOUT = 20;
   public static final int DEFAULT_AI_TRANSCRIPT_AUDIO_DURATION = 60;
   public static final String USER_QUOTA_PROPERTY = "ai.userQuota";
   public static final String LOG_STATS_PROPERTY = "ai.logStats";
   public static final String CURSOR_REPLACER = "{CURSOR}";
   public static final String AI_TOOLBOX_INTERNAL = "db";
   public static final String AI_TOOL_GET_TABLE_DETAILS = AIFunctionDescriptor.getFullFunctionId("db", "getTableDetails");
   public static final String AI_PROMPT_FEATURE_FULL_DDL = "fullDDL";
   public static final Pattern TOOLBOX_ID_PATTERN = Pattern.compile("[A-Za-z0-9]+");
   public static final int MAX_TOOLBOX_NAME_LENGTH = 80;

   private AIConstantsPro() {
   }
}
