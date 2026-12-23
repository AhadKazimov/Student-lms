/** The semester running on `today` ("2026-12-11"), else the next one to start, else the newest. */
export function currentSemester<T extends { startDate?: string | null; endDate?: string | null }>(list: T[], today: string): T | undefined {
  const dated = list.filter((s) => s.startDate && s.endDate)
  return dated.find((s) => s.startDate! <= today && today <= s.endDate!)
    ?? [...dated].filter((s) => s.startDate! > today).sort((a, b) => a.startDate!.localeCompare(b.startDate!))[0]
    ?? list[0]
}
