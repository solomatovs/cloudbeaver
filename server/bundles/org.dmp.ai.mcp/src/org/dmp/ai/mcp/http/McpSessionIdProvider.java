package org.dmp.ai.mcp.http;

/**
 * Minimal replacement for the commercial-only {@code com.dbeaver.model.security.SMSessionProvider}
 * (absent in the Community Edition). The original provider exposed a security-manager session whose
 * id was read via {@code getSmSession().getSessionId()}; here the transport provider only needs the
 * session id string, so this narrows the dependency to a single functional accessor.
 */
public interface McpSessionIdProvider {
   String getSessionId();
}
