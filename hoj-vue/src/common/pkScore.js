export function formatLadderScore(value) {
  return value == null ? '—' : String(Math.round(Number(value)));
}

export function formatLadderChange(value) {
  return value == null ? '—' : `${Number(value) > 0 ? '+' : ''}${Math.round(Number(value))}`;
}

// Use the server's versioned replay, never the legacy +10/-2 values.
export function ladderChartPoints(entries) {
  if (!entries.length) return [];
  const sorted = [...entries].sort((a, b) => new Date(a.endTime) - new Date(b.endTime) || a.matchId - b.matchId);
  return [{ ...sorted[0], matchId: 0, after: sorted[0].before }, ...sorted];
}
