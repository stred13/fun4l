export const MAX_LENGTH = 10_000

export type TextValues = { content: string; note: string; source: string }

/** Returns what is wrong with the text, or nothing if it can be saved. */
export function problemWith(content: string, maxLength = MAX_LENGTH) {
  if (!content.trim()) return 'Enter a text first.'
  if (content.length > maxLength) return `The text is too long. The limit is ${maxLength.toLocaleString('en')} characters.`
}

type Props = { values: TextValues; onChange: (values: TextValues) => void; maxLength?: number }

export function TextFields({ values, onChange, maxLength = MAX_LENGTH }: Props) {
  const { content, note, source } = values
  return (
    <>
      <label>
        Text
        <textarea
          rows={content.length > 1000 ? 15 : 5}
          value={content}
          onChange={(e) => onChange({ ...values, content: e.target.value })}
          aria-describedby="text-length"
        />
      </label>
      <p id="text-length" className={content.length > maxLength ? 'error' : 'quiet small'}>
        {content.length.toLocaleString('en')} of {maxLength.toLocaleString('en')} characters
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
