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

export const wordClass = (pos: string) => WORD_CLASSES[pos] ?? 'other'

export const describeFeatures = (features: string) =>
  features
    .split('|')
    .flatMap((feature) => FEATURES[feature] ?? [])
    .join(', ')

export const STATUS_LABELS = { LEARNING: 'Learning', KNOWN: 'Known' }
