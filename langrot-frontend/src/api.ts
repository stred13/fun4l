import { useCallback, useEffect, useState } from 'react'
import type { Language } from './language'

export type Page<T> = { items: T[]; page: number; totalPages: number; totalItems: number }

/** Every text is in one collection, and has its language. */
export type Collection = { id: number; language: Language; name: string; isDefault: boolean; texts: number }

export type TextStatus = 'PENDING' | 'ANALYZED' | 'FAILED'

export type TextSummary = {
  id: number
  content: string
  note: string | null
  source: string | null
  status: TextStatus
  createdAt: string
}

/** UTF-16 positions, the same as in JavaScript strings. The end is exclusive. */
export type Span = { start: number; end: number }

export type Word = Span & { form: string; lemma: string; pos: string; features: string }

type Rule = { id: string; name: string; structure: string; level: string; basic: boolean; category: string; subcategory: string | null }

export type RuleSummary = Rule & { exampleCount: number }

export type RuleDetail = Rule & { language: Language; explanationEn: string; explanationVi: string }

export type RuleExample = { sentenceId: number; textId: number; text: string; note: string | null; matches: Span[][] }

/** A rule on a sentence. Each match lists the words to highlight together. */
export type RuleTag = { ruleId: string; name: string; structure: string; origin: 'AUTO' | 'MANUAL'; matches: Span[][] }

export type PhraseKind = 'PHRASAL_VERB' | 'SEPARABLE_VERB' | 'VERB_PREPOSITION' | 'COLLOCATION'

export type Meaning = { definition: string; example: string }

/** A known phrase in a sentence, such as a phrasal verb or a collocation. */
export type FoundPhrase = {
  id: number
  text: string
  kind: PhraseKind
  meaningVi: string | null
  meanings: Meaning[]
  matches: Span[][]
}

export type Phrase = Omit<FoundPhrase, 'matches'> & { language: Language; source: 'WIKTIONARY' | 'APP' | 'MINE' }

/** A guess from my sentences. The text has the base forms, for example "make decision". */
export type Suggestion = {
  text: string
  count: number
  examples: { sentenceId: number; textId: number; text: string; spans: Span[] }[]
}

export type Sentence = { id: number; text: string; words: Word[]; rules: RuleTag[]; phrases: FoundPhrase[] }

export type TextDetail = TextSummary & {
  language: Language
  hasCorrections: boolean
  collection: { id: number; name: string }
  sentences: Sentence[]
}

/** The analysis of a text that is not saved. */
export type TextPreview = { sentences: Omit<Sentence, 'id'>[] }

/** The text of a PDF file, which is not saved. */
export type PdfText = { text: string; pages: number }

export type ImportResult = {
  added: number
  updated: number
  skipped: number
  collections: { id: number; name: string; added: number }[]
  problems: { line: number; message: string }[]
}

/** Texts that are saved but not analyzed yet. */
export type Pending = { pending: number; running: boolean }

export type SavedWord = {
  id: number
  language: Language
  lemma: string
  pos: string
  meaningEn: string | null
  meaningVi: string | null
  status: 'LEARNING' | 'KNOWN'
}

/** The spans are the places of the word in the sentence, in any form. */
export type WordSentence = { sentenceId: number; textId: number; text: string; note: string | null; spans: Span[] }

export type SearchResults = {
  sentences: Page<{ id: number; textId: number; text: string; note: string | null }>
  /** Nothing matched, so the sentences only contain similar words. */
  similarOnly: boolean
  rules: { id: string; name: string; structure: string }[]
  vocabulary: SavedWord[]
}

export type GraphNode = {
  id: string
  type: 'SENTENCE' | 'RULE' | 'WORD'
  label: string
  sentenceId: number | null
  textId: number | null
  ruleId: string | null
  /** The places of the searched word in a sentence. */
  highlights: Span[]
}

/** The target of a link is a rule or a word in the sentence. */
export type Graph = { language: Language; nodes: GraphNode[]; links: { sentence: string; target: string }[]; hidden: number }

export type LibrarySource = {
  id: string
  name: string
  type: 'SENTENCE' | 'CONVERSATION'
  licence: string
  licenceUrl: string
  homepage: string
  state: 'EMPTY' | 'DOWNLOADING' | 'FAILED' | 'READY'
  items: number
}

export type Library = {
  sources: LibrarySource[]
  topics: { id: string; name: string }[]
  /** Items that are not analyzed yet. */
  waiting: number
  analyzing: boolean
}

/** The turns of a conversation are separated by blank lines. */
export type LibraryItem = {
  id: number
  type: LibrarySource['type']
  topic: string
  content: string
  source: string
  sourceUrl: string
  rules: { id: string; name: string }[]
  /** My text, if I saved the item. */
  textId: number | null
  /** The places of the phrase that I searched. */
  highlights: Span[]
}

/** Sends a request to the backend. An error has a message that can be shown to the learner. */
export async function request<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  let response: Response
  try {
    response = await fetch('/api' + path, {
      method,
      signal,
      // The browser sets the content type of a form with a file.
      headers: body === undefined || body instanceof FormData ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined || body instanceof FormData ? body : JSON.stringify(body),
    })
  } catch (error) {
    if (signal?.aborted) throw error
    throw new Error('The backend cannot be reached. Is it running?', { cause: error })
  }
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new Error(problem?.detail ?? `The backend answered with an error (${response.status}).`)
  }
  return response.status === 204 ? (undefined as T) : response.json()
}

type Loaded<T> = { path: string; data?: T; error?: string }

/** Loads data and loads it again when the path changes. Without a path it does nothing. */
export function useLoad<T>(path: string | null) {
  const [loaded, setLoaded] = useState<Loaded<T>>()
  const [version, setVersion] = useState(0)

  useEffect(() => {
    if (path === null) return
    const controller = new AbortController()
    const finish = (result: Loaded<T>) => {
      if (!controller.signal.aborted) setLoaded(result)
    }
    request<T>('GET', path, undefined, controller.signal).then(
      (data) => finish({ path, data }),
      (error: Error) => finish({ path, error: error.message }),
    )
    return () => controller.abort()
  }, [path, version])

  const current = loaded?.path === path ? loaded : undefined
  return {
    data: current?.data,
    error: current?.error,
    reload: useCallback(() => setVersion((v) => v + 1), []),
    setData: (data: T) => {
      if (path !== null) setLoaded({ path, data })
    },
  }
}

/** Runs a change, such as a save, and keeps track of its progress and error. */
export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string>()

  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError(undefined)
    try {
      await action()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }
  return { busy, error, run, setError }
}
