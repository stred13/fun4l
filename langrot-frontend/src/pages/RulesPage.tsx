import { useLoad, type RuleSummary } from '../api'
import { Link } from '../router'
import { Loading, useTitle } from '../ui'

export function RulesPage() {
  useTitle('Rules')
  const { data: rules, error } = useLoad<RuleSummary[]>('/rules')
  if (!rules) return <Loading error={error} />
  return (
    <>
      <h1>Rules</h1>
      <div className="table">
        <table>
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
    </>
  )
}
