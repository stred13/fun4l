import { useState } from 'react'
import { request, useAction, type LibraryItem } from '../api'
import { Link } from '../router'
import { SentenceText } from '../SentenceText'
import { ErrorMessage } from '../ui'

const TURN_END = '\n\n'

/** The turns of a conversation. The highlights of the item count from its start, so each turn moves them. */
function turnsOf({ content, highlights }: LibraryItem) {
  let start = 0
  return content.split(TURN_END).map((text) => {
    const from = start
    start += text.length + TURN_END.length
    return {
      text,
      highlights: highlights
        .filter((span) => span.start >= from && span.end <= from + text.length)
        .map((span) => ({ start: span.start - from, end: span.end - from })),
    }
  })
}

type Props = { item: LibraryItem; topic?: string; /** Without it, the text goes into the default collection. */ collectionId?: number }

/** A sentence or conversation from the library, which I can save to my texts. */
export function LibraryItemCard({ item, topic, collectionId }: Props) {
  const [textId, setTextId] = useState(item.textId)
  const saving = useAction()
  const turns = turnsOf(item)

  const save = () =>
    saving.run(async () => {
      setTextId((await request<{ textId: number }>('POST', `/library/items/${item.id}/save${collectionId ? `?collectionId=${collectionId}` : ''}`)).textId)
    })

  return (
    <li>
      {item.type === 'CONVERSATION' ? (
        <ol className="turns">
          {turns.map((turn, i) => (
            <li key={i}>
              <strong>{i % 2 === 0 ? 'A' : 'B'}</strong>
              <SentenceText text={turn.text} highlights={turn.highlights} />
            </li>
          ))}
        </ol>
      ) : (
        <p className="example">
          <SentenceText text={item.content} highlights={item.highlights} />
        </p>
      )}
      <p className="quiet small">
        {topic && `${topic} · `}
        <a href={item.sourceUrl}>{item.source}</a>
        {item.rules.length > 0 && ` · ${item.rules.map((rule) => rule.name).join(', ')}`}
      </p>
      {textId === null ? (
        <button disabled={saving.busy} onClick={save} aria-label={`Save to my cards: ${turns[0]?.text}`}>
          {saving.busy ? 'Saving…' : 'Save to my cards'}
        </button>
      ) : (
        <p role="status">
          Saved. <Link href={`/texts/${textId}`}>Open the card</Link>
        </p>
      )}
      <ErrorMessage>{saving.error}</ErrorMessage>
    </li>
  )
}
