export const MAX_LENGTH = 10_000

export type TextValues = { content: string; note: string; source: string }

/** Returns what is wrong with the text, or nothing if it can be saved. */
export function problemWith(content: string) {
  if (!content.trim()) return 'Enter a text first.'
  if (content.length > MAX_LENGTH) return `The text is too long. The limit is ${MAX_LENGTH.toLocaleString('en')} characters.`
}

export function TextFields({ values, onChange }: { values: TextValues; onChange: (values: TextValues) => void }) {
  const { content, note, source } = values
  return (
    <>
      <label>
        Text
        <textarea
          rows={5}
          value={content}
          onChange={(e) => onChange({ ...values, content: e.target.value })}
          aria-describedby="text-length"
        />
      </label>
      <p id="text-length" className={content.length > MAX_LENGTH ? 'error' : 'quiet small'}>
        {content.length.toLocaleString('en')} of {MAX_LENGTH.toLocaleString('en')} characters
      </p>
      <div className="two-columns">
        <label>
          Note (optional)
          <textarea rows={2} value={note} onChange={(e) => onChange({ ...values, note: e.target.value })} />
        </label>
        <label>
          Source (optional)
          <input value={source} onChange={(e) => onChange({ ...values, source: e.target.value })} />
        </label>
      </div>
    </>
  )
}
