/*
 * CloudBeaver - Cloud Database Manager
 * Copyright (C) 2020-2025 DBeaver Corp and others
 *
 * Licensed under the Apache License, Version 2.0.
 */
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';

import { MessageMarkdown } from './MessageMarkdown.js';

describe('MessageMarkdown', () => {
  it('renders paragraphs, strong and inline code chips', () => {
    const html = renderToStaticMarkup(<MessageMarkdown content="В базе данных `postgres` **доступны** следующие схемы:" />);

    expect(html).toContain('<p>');
    expect(html).toContain('<strong>доступны</strong>');
    expect(html).toMatch(/<code[^>]*>postgres<\/code>/);
  });

  it('renders bulleted and numbered lists', () => {
    const html = renderToStaticMarkup(<MessageMarkdown content={'- `public`\n- `pg_catalog`\n\n1. first\n2. second'} />);

    expect(html).toContain('<ul');
    expect(html).toContain('<ol');
    expect(html).toMatch(/<li[^>]*>first<\/li>/);
    expect(html).toMatch(/<li[^>]*><code[^>]*>public<\/code><\/li>/);
  });

  it('renders fenced code blocks through MessageCodeBlock with a language label', () => {
    // `sql` blocks render as the SQL widget (FE-8) which requires DI services,
    // so the plain code block path is tested with a different language.
    const html = renderToStaticMarkup(<MessageMarkdown content={'Пример:\n\n```json\n{"a": 1}\n```'} />);

    expect(html).toMatch(/<code[^>]*>json<\/code>/);
    expect(html).toMatch(/<pre[^>]*><code>\{&quot;a&quot;: 1\}<\/code><\/pre>/);
  });

  it('renders fenced code blocks without a language', () => {
    const html = renderToStaticMarkup(<MessageMarkdown content={'```\nplain text\n```'} />);

    expect(html).toMatch(/<pre[^>]*><code>plain text<\/code><\/pre>/);
  });
});
