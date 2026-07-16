/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { type IConnectionInfoParams, ConnectionInfoResource } from '@cloudbeaver/core-connections';
import { injectable } from '@cloudbeaver/core-di';
import { NotificationService } from '@cloudbeaver/core-events';
import { getNodePlainName, type NavNode } from '@cloudbeaver/core-navigation-tree';

import { AiAssistSystemMessageService, AiIntegrationPromptGenerator, AiSystemMessageType } from './AiAssistSystemMessageService.js';

/**
 * Navigation tree integration: "Explain / describe object" (OBJECT_DESCRIBE).
 * Creates a conversation and pushes a DESCRIBE system message for a nav node.
 */
@injectable(() => [AiAssistSystemMessageService, ConnectionInfoResource, NotificationService])
export class AiAssistNodeMetadataService {
  constructor(
    private readonly systemMessageService: AiAssistSystemMessageService,
    private readonly connectionInfoResource: ConnectionInfoResource,
    private readonly notificationService: NotificationService,
  ) {}

  getNodeConnectionKey(node: NavNode | undefined): IConnectionInfoParams | null {
    if (!node?.projectId) {
      return null;
    }

    return this.connectionInfoResource.getConnectionIdForNodeId(node.projectId, node.uri) ?? null;
  }

  async describeNode(node: NavNode): Promise<void> {
    try {
      const connectionKey = this.getNodeConnectionKey(node);

      if (!connectionKey) {
        return;
      }

      await this.systemMessageService.startSystemMessage(connectionKey, AiIntegrationPromptGenerator.ObjectDescribe, AiSystemMessageType.Describe, {
        // the server-side handler (`WebServiceAI.getDescribeObjectMessage`) reads `nodePath`
        nodePath: node.uri,
        objectName: getNodePlainName(node),
        nodeType: node.nodeType,
      });
    } catch (exception: any) {
      this.notificationService.logException(exception, 'plugin_ai_assist_integrations_explain_node_fail');
    }
  }
}
