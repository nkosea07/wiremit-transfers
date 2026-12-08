// Preview only. The server calculates the real fee; its response is the source of truth.
// Same rule as FeeCalculator.java: 3% of the amount, rounded HALF_UP to cents, minimum $2.00.
// Works in whole cents so floating-point drift can't creep in (0.1 + 0.2 !== 0.3).

const RATE_PERCENT = 3
const MIN_FEE_CENTS = 200

export interface FeeEstimate {
  fee: number
  total: number
}

export function estimateFee(amount: number): FeeEstimate | null {
  if (!Number.isFinite(amount) || amount <= 0) return null

  const amountCents = Math.round(amount * 100)
  // Integer HALF_UP: add half the divisor before flooring.
  const percentCents = Math.floor((amountCents * RATE_PERCENT + 50) / 100)
  const feeCents = Math.max(percentCents, MIN_FEE_CENTS)

  return { fee: feeCents / 100, total: (amountCents + feeCents) / 100 }
}
