import { ApiError } from './api'

export interface FormErrors {
  fields: Record<string, string>
  banner: string | null
}

export const NO_ERRORS: FormErrors = { fields: {}, banner: null }

/**
 * Splits an error from the API into messages for the form's own fields (shown under each field) and
 * everything else (shown in a banner).
 */
export function toFormErrors(error: unknown, fieldNames: string[]): FormErrors {
  if (!(error instanceof ApiError)) {
    return { fields: {}, banner: 'Could not reach the server. Check your connection and try again.' }
  }
  if (!error.errors) {
    return { fields: {}, banner: error.detail }
  }
  const fields: Record<string, string> = {}
  const others: string[] = []
  for (const [name, message] of Object.entries(error.errors)) {
    if (fieldNames.includes(name)) fields[name] = message
    else others.push(message)
  }
  return { fields, banner: others.length > 0 ? others.join(' ') : null }
}
