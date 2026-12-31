type Values = { meaningEn: string; meaningVi: string }

export function Meanings({ values, onChange }: { values: Values; onChange: (values: Values) => void }) {
  return (
    <>
      <label>
        English meaning
        <input lang="en" value={values.meaningEn} onChange={(e) => onChange({ ...values, meaningEn: e.target.value })} />
      </label>
      <label>
        Vietnamese meaning
        <input lang="vi" value={values.meaningVi} onChange={(e) => onChange({ ...values, meaningVi: e.target.value })} />
      </label>
    </>
  )
}
