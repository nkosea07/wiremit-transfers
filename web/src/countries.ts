// Countries offered for recipients: the ones wiremit.com lists, Zimbabwe first.
// The server accepts any ISO 3166 country code; this list only keeps the picker short.
export const RECIPIENT_COUNTRIES = ['ZW', 'ZA', 'ZM', 'MZ', 'GH', 'SL', 'GB', 'US', 'PL']

const names = new Intl.DisplayNames(['en'], { type: 'region' })

/** "ZW" -> "Zimbabwe". Falls back to the code itself. */
export function countryName(code: string): string {
  return names.of(code) ?? code
}
