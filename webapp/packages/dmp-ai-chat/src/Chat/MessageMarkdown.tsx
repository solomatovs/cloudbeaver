/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { observer } from 'mobx-react-lite';
import ReactMarkdown, { type Components } from 'react-markdown';
import remarkGfm from 'remark-gfm';

import { s, useS } from '@cloudbeaver/core-blocks';

import { MessageCodeBlock } from './MessageCodeBlock.js';
import style from './MessageMarkdown.module.css';

interface Props {
  content: string;
}

interface ICodeBlock {
  language?: string;
  code: string;
}

/** Minimal structural shape of a hast node passed by react-markdown. */
interface IHastNode {
  type?: string;
  tagName?: string;
  value?: unknown;
  properties?: { className?: unknown };
  children?: IHastNode[];
}

function collectText(node: IHastNode | undefined): string {
  if (!node) {
    return '';
  }

  if (node.type === 'text') {
    return String(node.value ?? '');
  }

  return (node.children ?? []).map(collectText).join('');
}

function extractCodeBlock(node: IHastNode | undefined): ICodeBlock {
  const codeNode = node?.children?.find(child => child.type === 'element' && child.tagName === 'code');
  const classNames = codeNode?.properties?.className;
  const language = (Array.isArray(classNames) ? classNames : [])
    .filter((name): name is string => typeof name === 'string')
    .find(name => name.startsWith('language-'))
    ?.replace('language-', '');

  return { language, code: collectText(codeNode).replace(/\n$/, '') };
}

/**
 * Markdown renderer for assistant messages (GAP-08): paragraphs, bulleted and
 * numbered lists, strong emphasis and inline code chips. Fenced code blocks
 * are delegated to MessageCodeBlock — the FE-8 (GAP-09) extension point.
 */
export const MessageMarkdown = observer<Props>(function MessageMarkdown({ content }) {
  const styles = useS(style);

  const components: Components = {
    code: ({ className, children }) => <code className={s(styles, { inlineCode: true }, className)}>{children}</code>,
    pre: ({ node }) => <MessageCodeBlock {...extractCodeBlock(node as IHastNode | undefined)} />,
    // wide GFM tables scroll inside their own container instead of stretching the panel
    table: ({ children }) => (
      <div className={s(styles, { tableWrapper: true })}>
        <table>{children}</table>
      </div>
    ),
  };

  return (
    <div className={s(styles, { markdown: true })}>
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={components}>
        {content}
      </ReactMarkdown>
    </div>
  );
});
