import { describe, expect, it } from 'vitest'
import { csvLine } from './download'

describe('csvLine', () => {
  it('quotes separators, quotes and line breaks', () => {
    expect(csvLine(['a', 'b, c', 'say "hi"', null, 'x\ny'])).toBe('a,"b, c","say ""hi""",,"x\ny"')
  })

  // The server takes the mark off again: the same cases are in CsvTableTest.
  it.each([
    ['=1+1', "'=1+1"],
    ['+994501234567', "'+994501234567"],
    ['- check question 3', "'- check question 3"],
    ['@x', "'@x"],
    ['\t=1', "'\t=1"],
    ["'=typed with a mark", "''=typed with a mark"],
  ])('marks %j, which a spreadsheet would run', (typed, cell) => {
    expect(csvLine([typed])).toBe(cell)
  })

  it.each(['Good work', "'quoted' word", 'a=b', '8.5', 'ali-v@uni.edu'])('leaves %j alone', (typed) => {
    expect(csvLine([typed])).toBe(typed)
  })

  it('marks and quotes a cell that needs both', () => {
    expect(csvLine(['=HYPERLINK("http://x","y")'], ';')).toBe(`"'=HYPERLINK(""http://x"",""y"")"`)
  })
})
