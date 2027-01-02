import { render, screen } from '@testing-library/react'
import { vi } from 'vitest'
import type { Collection, RuleTag, Sentence, TextDetail } from './api'
import { App } from './App'

export type Call = { method: string; path: string; body: unknown }

type Answer = unknown | ((call: Call) => unknown)

export const mine: Collection = { id: 1, language: 'en', name: 'My texts', isDefault: true, texts: 0 }

/** An answer with an error status. */
export class Problem {
  constructor(
    readonly status: number,
    readonly detail: string,
  ) {}
}

/** Replaces the backend. The keys look like "GET /texts/1". Returns the list of calls. */
export function fakeBackend(answers: Record<string, Answer>) {
  const calls: Call[] = []
  answers = {
    'GET /texts/pending': { pending: 0, running: false },
    'GET /collections': [mine],
    'GET /collections/1': mine,
    ...answers,
  }
  vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
    const call = {
      method: init.method!,
      path: url.replace(/^\/api/, ''),
      body: init.body instanceof FormData ? init.body : init.body ? JSON.parse(init.body as string) : undefined,
    }
    calls.push(call)
    const key = `${call.method} ${call.path}`
    if (!(key in answers)) throw new Error(`The test has no answer for ${key}`)
    const answer = answers[key]
    const result = typeof answer === 'function' ? answer(call) : answer
    if (result instanceof Problem) return Response.json({ detail: result.detail }, { status: result.status })
    return result === undefined ? new Response(null, { status: 204 }) : Response.json(result)
  })
  return calls
}

export function open(path: string) {
  window.history.replaceState(null, '', path)
  return render(<App />)
}

/** Opens a collection and waits for its forms. */
export async function openCollection() {
  open('/collections/1')
  await screen.findByRole('heading', { name: 'Add card' })
}

export function page<T>(items: T[], { page = 0, totalPages = 1 } = {}) {
  return { items, page, totalPages, totalItems: items.length }
}

export function sentence(text: string, more: Partial<Sentence> = {}): Sentence {
  return { id: 1, text, words: [], rules: [], phrases: [], ...more }
}

/** Finds the words in the sentence, so that a test does not need to count positions. */
export function rule(name: string, text: string, ...words: string[]): RuleTag {
  const match = words.map((word) => ({ start: text.indexOf(word), end: text.indexOf(word) + word.length }))
  const ruleId = name.toLowerCase().replaceAll(' ', '-')
  return { ruleId, name, structure: `structure of ${name}`, origin: 'AUTO', matches: [match] }
}

export function text(more: Partial<TextDetail> = {}): TextDetail {
  return {
    id: 1,
    language: 'en',
    content: 'It rains.',
    note: null,
    source: null,
    status: 'ANALYZED',
    createdAt: '2026-12-31T10:00:00Z',
    hasCorrections: false,
    collection: { id: 1, name: 'My texts' },
    sentences: [sentence('It rains.')],
    ...more,
  }
}
