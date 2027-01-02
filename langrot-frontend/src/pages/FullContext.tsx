import { useEffect, useRef, useState } from 'react'
import { useLoad, type Sentence, type TextDetail } from '../api'
import { ErrorMessage } from '../ui'

type Props = { textId: number; sentenceId: number }

/** Shows the whole text around a sentence. A text with only this sentence has nothing more to show. */
export function FullContext({ textId, sentenceId }: Props) {
  const { data: text, error } = useLoad<TextDetail>(`/texts/${textId}`)
  const [open, setOpen] = useState(false)

  if (!text) return <ErrorMessage>{error}</ErrorMessage>
  if (text.sentences.length < 2) return null
  return (
    <>
      <button aria-expanded={open} onClick={() => setOpen(!open)}>
        {open ? 'Hide full context' : 'Show full context'}
      </button>
      {open && <Context text={text} sentenceId={sentenceId} />}
    </>
  )
}

function Context({ text, sentenceId }: { text: TextDetail; sentenceId: number }) {
  const box = useRef<HTMLDivElement>(null)
  const sentence = useRef<HTMLElement>(null)
  const { content } = text
  const place = placeOf(text.sentences, content, sentenceId)

  // In a long text, start at the sentence. Only the box scrolls, not the page.
  useEffect(() => {
    if (box.current && sentence.current) {
      box.current.scrollTop = sentence.current.offsetTop - box.current.clientHeight / 3
    }
  }, [content, sentenceId])

  return (
    <div ref={box} className="context" role="region" aria-label="Full context" tabIndex={0} lang={text.language}>
      {place ? (
        <>
          {content.slice(0, place.start)}
          <mark ref={sentence}>{content.slice(place.start, place.end)}</mark>
          {content.slice(place.end)}
        </>
      ) : (
        content
      )}
    </div>
  )
}

/** Goes through the sentences in order, because the same sentence can be in a text twice. */
function placeOf(sentences: Sentence[], content: string, sentenceId: number) {
  let position = 0
  for (const { id, text } of sentences) {
    const start = content.indexOf(text, position)
    if (start < 0) return undefined
    position = start + text.length
    if (id === sentenceId) return { start, end: position }
  }
  return undefined
}
