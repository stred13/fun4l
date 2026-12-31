import type { RuleSummary } from './api'

export type RuleGroup = { name: string | null; rules: RuleSummary[] }
export type RuleCategory = { name: string; groups: RuleGroup[] }

/** Puts the rules into categories and subcategories. The backend already sends them in the right order. */
export function groupRules(rules: RuleSummary[]): RuleCategory[] {
  const categories: RuleCategory[] = []
  for (const rule of rules) {
    let category = categories.find((c) => c.name === rule.category)
    if (!category) categories.push((category = { name: rule.category, groups: [] }))
    let group = category.groups.find((g) => g.name === rule.subcategory)
    if (!group) category.groups.push((group = { name: rule.subcategory, rules: [] }))
    group.rules.push(rule)
  }
  return categories
}
