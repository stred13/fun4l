import { useState } from 'react'
import type { TextPreview, Word } from '../api'
import { highlightsOf, SentenceText } from '../SentenceText'
import { FoundPhrases } from './FoundPhrases'
import { GrammarPanel } from './GrammarPanel'
import { WordDetails } from './WordPanel'

/** The sentences of a text that is not saved, with their rules and words. */
export function PreviewSentences({ preview }: { preview: TextPreview }) {
  const [{ index, ruleId, phraseId, word }, setSelection] = useState<{
    index: number
    ruleId?: string
    phraseId?: number
    word?: Word
  }>({ index: 0 })
  const selected = preview.sentences[index]

  return (
    <section aria-labelledby="analysis">
      <h2 id="analysis">Analysis</h2>
      <p role="status">This text is not saved yet. Press “Save” to keep it as a card.</p>
      {selected && (
        <div className="with-panel">
          <ol className="sentences">
            {preview.sentences.map((sentence, i) => (
              <li key={i} className={i === index ? 'selected' : undefined}>
                <p>
                  <SentenceText
                    text={sentence.text}
                    highlights={i === index ? highlightsOf(sentence, ruleId, phraseId) : []}
                    words={sentence.words}
                    selectedWords={i === index && word ? [word] : []}
                    tabStops={i === index}
                    onSelectWord={(clicked) =>
                      setSelection({
                        index: i,
                        ruleId: i === index ? ruleId : undefined,
                        phraseId: i === index ? phraseId : undefined,
                        word: clicked === word ? undefined : clicked,
                      })
                    }
                  />
                </p>
                <button
                  aria-pressed={i === index}
                  aria-label={`Show the grammar of: ${sentence.text}`}
                  onClick={() => setSelection({ index: i })}
                >
                  {i === index ? 'Selected' : 'Show grammar'}
                </button>
              </li>
            ))}
          </ol>
          <aside className="panel" aria-label="Details">
            {word ? (
              <section aria-labelledby="word">
                <h2 id="word">Word</h2>
                <WordDetails word={word} />
              </section>
            ) : (
              <p className="quiet small">Select a word in a sentence to see its details.</p>
            )}
            <GrammarPanel
              key={index}
              preview
              sentence={{ id: index, ...selected }}
              selectedRule={ruleId}
              onSelectRule={(id) => setSelection({ index, word, ruleId: id })}
            />
            <FoundPhrases
              preview
              phrases={selected.phrases}
              selected={phraseId}
              onSelect={(id) => setSelection({ index, word, phraseId: id })}
            />
          </aside>
        </div>
      )}
    </section>
  )
}
