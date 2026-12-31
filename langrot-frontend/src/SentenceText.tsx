import type { ReactNode } from 'react'
import type { RuleTag, Span } from './api'

/** The words of a rule in the order of the sentence, each one once. */
export function spansOf(rule: Pick<RuleTag, 'matches'>): Span[] {
  const byStart = new Map(rule.matches.flat().map((span) => [span.start, span]))
  return [...byStart.values()].sort((a, b) => a.start - b.start)
}

/** Shows a sentence with some words highlighted. */
export function SentenceText({ text, highlights }: { text: string; highlights: Span[] }) {
  const parts: ReactNode[] = []
  let position = 0
  for (const { start, end } of highlights) {
    if (start < position) continue
    parts.push(text.slice(position, start), <mark key={start}>{text.slice(start, end)}</mark>)
    position = end
  }
  parts.push(text.slice(position))
  return <span lang="en">{parts}</span>
}
