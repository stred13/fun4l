import type { ReactNode } from 'react'
import type { RuleTag, Sentence, Span, Word } from './api'
import { useLanguage } from './language'

/** The words of a rule in the order of the sentence, each one once. */
export function spansOf(rule: Pick<RuleTag, 'matches'>): Span[] {
  const byStart = new Map(rule.matches.flat().map((span) => [span.start, span]))
  return [...byStart.values()].sort((a, b) => a.start - b.start)
}

/** The words to highlight for the selected rule of a sentence. */
export function highlightsIn(sentence: Pick<Sentence, 'rules'>, ruleId?: string) {
  const rule = sentence.rules.find((r) => r.ruleId === ruleId)
  return rule ? spansOf(rule) : []
}

/** The words to highlight for a selected rule or phrase. Only one of them is selected at a time. */
export function highlightsOf(sentence: Pick<Sentence, 'rules' | 'phrases'>, ruleId?: string, phraseId?: number) {
  const phrase = sentence.phrases.find((p) => p.id === phraseId)
  return phrase ? spansOf(phrase) : highlightsIn(sentence, ruleId)
}

type Props = {
  text: string
  highlights: Span[]
  /** Makes these words selectable. */
  words?: Word[]
  selectedWords?: Word[]
  onSelectWord?: (word: Word) => void
  /** Whether the Tab key stops at the words. */
  tabStops?: boolean
}

/** Shows a sentence with some words highlighted. */
export function SentenceText({ text, highlights, words = [], selectedWords = [], onSelectWord, tabStops = true }: Props) {
  const language = useLanguage()
  const wordAt = new Map(words.map((word) => [word.start, word]))
  const highlighted = new Set(highlights.map((span) => span.start))
  const pieces = [...words, ...highlights.filter((span) => !wordAt.has(span.start))].sort((a, b) => a.start - b.start)

  const parts: ReactNode[] = []
  let position = 0
  for (const { start, end } of pieces) {
    if (start < position) continue
    parts.push(text.slice(position, start))
    const form = text.slice(start, end)
    const word = wordAt.get(start)
    const content = word ? (
      <button
        key={start}
        className="word"
        tabIndex={tabStops ? 0 : -1}
        aria-pressed={selectedWords.includes(word)}
        onClick={() => onSelectWord?.(word)}
      >
        {form}
      </button>
    ) : (
      form
    )
    parts.push(highlighted.has(start) ? <mark key={start}>{content}</mark> : content)
    position = end
  }
  parts.push(text.slice(position))
  return <span lang={language}>{parts}</span>
}
