const usd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })

export function formatUsd(value: number): string {
  return usd.format(value)
}

/** Server timestamps are UTC; show them in the viewer's local time. */
export function formatLocalTime(iso: string): string {
  return new Date(iso).toLocaleString()
}
