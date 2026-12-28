import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterEach } from 'vitest'

afterEach(() => {
  cleanup()
  sessionStorage.clear()
})

// The first screen of a file can take over a second to appear on a busy computer (the default wait is one second).
configure({ asyncUtilTimeout: 5000 })
