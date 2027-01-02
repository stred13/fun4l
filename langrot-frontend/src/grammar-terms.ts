import type { Language } from './language'

const WORD_CLASSES: Record<string, string> = {
  ADJ: 'adjective',
  ADP: 'preposition or particle',
  ADV: 'adverb',
  AUX: 'auxiliary verb',
  CCONJ: 'conjunction',
  DET: 'determiner',
  INTJ: 'interjection',
  NOUN: 'noun',
  NUM: 'number',
  PART: 'particle',
  PRON: 'pronoun',
  PROPN: 'name',
  SCONJ: 'conjunction',
  VERB: 'verb',
}

/** The features that help a learner. The others are left out. */
const FEATURES: Record<string, string> = {
  'Tense=Past': 'past',
  'Tense=Pres': 'present',
  'Aspect=Perf': 'perfect',
  'Aspect=Prog': 'progressive',
  'VerbForm=Inf': 'base form',
  'VerbForm=Part': 'participle',
  'VerbForm=Ger': 'gerund',
  'Number=Sing': 'singular',
  'Number=Plur': 'plural',
  'Person=1': 'first person',
  'Person=2': 'second person',
  'Person=3': 'third person',
  'Degree=Cmp': 'comparative',
  'Degree=Sup': 'superlative',
}

/** German endings show more than English ones. */
const GERMAN_FEATURES: Record<string, string> = {
  ...FEATURES,
  'Case=Nom': 'nominative',
  'Case=Acc': 'accusative',
  'Case=Dat': 'dative',
  'Case=Gen': 'genitive',
  'Gender=Masc': 'masculine',
  'Gender=Fem': 'feminine',
  'Gender=Neut': 'neuter',
  'Mood=Imp': 'command',
  'Mood=Sub': 'Konjunktiv',
}

export const wordClass = (pos: string) => WORD_CLASSES[pos] ?? 'other'

export const describeFeatures = (features: string, language: Language) =>
  features
    .split('|')
    .flatMap((feature) => (language === 'de' ? GERMAN_FEATURES : FEATURES)[feature] ?? [])
    .join(', ')

export const STATUS_LABELS = { LEARNING: 'Learning', KNOWN: 'Known' }
