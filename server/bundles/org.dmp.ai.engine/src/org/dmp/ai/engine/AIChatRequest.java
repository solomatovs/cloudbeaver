package org.dmp.ai.engine;

import java.util.List;
import org.jkiss.dbeaver.model.ai.AIConfirmation;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;

public record AIChatRequest(AIDatabaseContext context, List<AIMessage> messages, AIConfirmation confirmation) {
}
