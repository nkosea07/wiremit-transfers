/** "•••• 0011", read out by screen readers as "number ending 0011" instead of four bullets. */
export function MaskedNumber({ masked }: { masked: string }) {
  const lastDigits = masked.replace(/[^0-9]/g, '')
  return (
    <>
      <span aria-hidden="true" className="masked">{masked}</span>
      <span className="visually-hidden">{lastDigits ? `number ending ${lastDigits}` : 'number hidden'}</span>
    </>
  )
}
