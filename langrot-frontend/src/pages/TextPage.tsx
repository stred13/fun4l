import { useState } from 'react'
import { request, useAction, useLoad, type Sentence, type TextDetail, type Word } from '../api'
import { useLanguageOf } from '../language'
import { Link, navigate, useLocation } from '../router'
import { highlightsOf, SentenceText } from '../SentenceText'
import { ErrorMessage, formatDate, Loading, StatusNote, useTitle } from '../ui'
import { EditText } from './EditText'
import { FoundPhrases } from './FoundPhrases'
import { GrammarPanel } from './GrammarPanel'
import { PhrasePanel, WordPanel } from './WordPanel'

export function TextPage({ id }: { id: string }) {
  useTitle('Card')
  const { data: text, error, setData, reload } = useLoad<TextDetail>(`/texts/${id}`)
  useLanguageOf(text)
  const analysis = useAction()
  const deletion = useAction()
  const [editing, setEditing] = useState(false)
  const linkedSentence = Number(useLocation().params.get('sentence'))
  const [selection, setSelection] = useState<{ sentenceId?: number; ruleId?: string; phraseId?: number; words?: Word[]; phrase?: boolean }>({})

  if (!text) return <Loading error={error} />

  const collection = `/collections/${text.collection.id}`

  const analyzeAgain = () =>
    analysis.run(async () => setData(await request<TextDetail>('POST', `/texts/${id}/analyze`)))

  function remove() {
    if (!window.confirm('Delete this card with its sentences and rules? You cannot undo this.')) return
    void deletion.run(async () => {
      await request('DELETE', `/texts/${id}`)
      navigate(collection, { replace: true })
    })
  }

  const selectedId = selection.sentenceId ?? linkedSentence
  const selected = text.sentences.find((sentence) => sentence.id === selectedId) ?? text.sentences[0]
  // The words are new objects after an analysis, so find the selected one again by its place.
  const words = (selected?.words ?? []).filter((w) =>
    selection.words?.some((old) => old.start === w.start && old.form === w.form),
  )
  const [word] = words

  function selectWord(sentence: Sentence, clicked: Word) {
    if (sentence !== selected) return setSelection({ sentenceId: sentence.id, words: [clicked] })
    const others = words.filter((w) => w !== clicked)
    const removed = others.length < words.length
    const next = removed ? (selection.phrase ? others : []) : selection.phrase ? [...words, clicked] : [clicked]
    setSelection({ ...selection, sentenceId: sentence.id, words: next, phrase: selection.phrase && next.length > 0 })
  }

  return (
    <>
      <Link href={collection}>← {text.collection.name}</Link>
      <h1>Card</h1>
      {editing ? (
        <EditText
          text={text}
          onCancel={() => setEditing(false)}
          onSaved={(saved) => {
            setData(saved)
            setEditing(false)
          }}
        />
      ) : (
        <>
          <p className="quiet">
            Added {formatDate(text.createdAt)}
            {text.source && ` · ${text.source}`} <StatusNote status={text.status} />
          </p>
          {text.note && <p className="note">{text.note}</p>}
          <div className="actions">
            <button onClick={analyzeAgain} disabled={analysis.busy}>
              {analysis.busy ? 'Analyzing…' : 'Analyze again'}
            </button>
            <button onClick={() => setEditing(true)}>Edit</button>
            <button onClick={remove} disabled={deletion.busy}>
              Delete
            </button>
          </div>
        </>
      )}
      <ErrorMessage>{analysis.error ?? deletion.error}</ErrorMessage>
      {selected ? (
        <div className="with-panel">
          <ol className="sentences">
            {text.sentences.map((sentence) => (
              <li key={sentence.id} className={sentence === selected ? 'selected' : undefined}>
                <p>
                  <SentenceText
                    text={sentence.text}
                    highlights={sentence === selected ? highlightsOf(sentence, selection.ruleId, selection.phraseId) : []}
                    words={sentence.words}
                    selectedWords={sentence === selected ? words : []}
                    tabStops={sentence === selected}
                    onSelectWord={(w) => selectWord(sentence, w)}
                  />
                </p>
                <button
                  aria-pressed={sentence === selected}
                  aria-label={`Show the grammar of: ${sentence.text}`}
                  onClick={() => setSelection({ sentenceId: sentence.id })}
                >
                  {sentence === selected ? 'Selected' : 'Show grammar'}
                </button>
              </li>
            ))}
          </ol>
          <aside className="panel" aria-label="Details">
            {word && selection.phrase ? (
              <PhrasePanel words={words} onCancel={() => setSelection({ ...selection, words: [], phrase: false })} />
            ) : word ? (
              <WordPanel
                key={word.start}
                word={word}
                onMakePhrase={() => setSelection({ ...selection, phrase: true })}
              />
            ) : (
              <p className="quiet small">Select a word in a sentence to see its details.</p>
            )}
            <GrammarPanel
              key={selected.id}
              sentence={selected}
              onChanged={reload}
              selectedRule={selection.ruleId}
              onSelectRule={(ruleId) => setSelection({ ...selection, sentenceId: selected.id, ruleId, phraseId: undefined })}
            />
            <FoundPhrases
              phrases={selected.phrases}
              selected={selection.phraseId}
              onSelect={(phraseId) => setSelection({ ...selection, sentenceId: selected.id, phraseId, ruleId: undefined })}
            />
          </aside>
        </div>
      ) : (
        <>
          {text.status === 'PENDING' && (
            <p>The card is saved, but the analyzer was not available. Press “Analyze again” to try once more.</p>
          )}
          <p className="plain-text">{text.content}</p>
        </>
      )}
    </>
  )
}
