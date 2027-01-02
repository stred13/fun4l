import { cleanup, configure } from '@testing-library/react'
import { afterEach, beforeEach, vi } from 'vitest'
import { chooseLanguage } from './language'

beforeEach(() => {
  window.scrollTo = () => {}
  chooseLanguage('en')
  window.history.replaceState(null, '', '/')
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

// The default of 1 second is too short when the computer is busy.
configure({ asyncUtilTimeout: 5000 })
