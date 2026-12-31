import type { RuleSummary } from './api'
import { groupRules } from './rule-groups'

/** The rules as options of a select, grouped by category. */
export function RuleOptions({ rules }: { rules: RuleSummary[] }) {
  return groupRules(rules).flatMap((category) =>
    category.groups.map((group) => {
      const label = group.name ? `${category.name}: ${group.name}` : category.name
      return (
        <optgroup key={label} label={label}>
          {group.rules.map((rule) => (
            <option key={rule.id} value={rule.id}>
              {rule.name}
            </option>
          ))}
        </optgroup>
      )
    }),
  )
}
