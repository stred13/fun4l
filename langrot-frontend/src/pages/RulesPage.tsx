import { useLoad, type RuleSummary } from '../api'
import { inLanguage, useLanguage } from '../language'
import { Link } from '../router'
import { groupRules } from '../rule-groups'
import { Loading, useTitle } from '../ui'

export function RulesPage() {
  useTitle('Rules')
  const { data: rules, error } = useLoad<RuleSummary[]>(inLanguage('/rules', useLanguage()))
  if (!rules) return <Loading error={error} />
  const categories = groupRules(rules)
  return (
    <>
      <h1>Rules</h1>
      <nav aria-label="Categories">
        <ul className="category-links">
          {categories.map((category, i) => (
            <li key={category.name}>
              <a href={`#category-${i}`}>{category.name}</a>
            </li>
          ))}
        </ul>
      </nav>
      {categories.map((category, i) => (
        <section key={category.name} aria-labelledby={`category-${i}`}>
          <h2 id={`category-${i}`}>{category.name}</h2>
          {category.groups.map((group) => (
            <div key={group.name}>
              {group.name && <h3>{group.name}</h3>}
              <RuleTable rules={group.rules} label={group.name ?? category.name} />
            </div>
          ))}
        </section>
      ))}
    </>
  )
}

function RuleTable({ rules, label }: { rules: RuleSummary[]; label: string }) {
  return (
    <div className="table">
      <table className="rule-table" aria-label={label}>
        <thead>
          <tr>
            <th scope="col">Rule</th>
            <th scope="col">Structure</th>
            <th scope="col">Level</th>
            <th scope="col" className="number">
              My examples
            </th>
          </tr>
        </thead>
        <tbody>
          {rules.map((rule) => (
            <tr key={rule.id}>
              <th scope="row">
                <Link href={`/rules/${rule.id}`}>{rule.name}</Link>
              </th>
              <td>{rule.structure}</td>
              <td>{rule.level}</td>
              <td className="number">{rule.exampleCount}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
