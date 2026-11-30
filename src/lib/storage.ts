import { Preferences } from '@capacitor/preferences'

export async function loadObject<T extends object>(key: string, fallback: T): Promise<T> {
  try {
    const { value } = await Preferences.get({ key })
    return value ? { ...fallback, ...JSON.parse(value) } : fallback
  } catch {
    return fallback
  }
}

export async function loadArray<T>(key: string): Promise<T[]> {
  try {
    const { value } = await Preferences.get({ key })
    const parsed = value ? JSON.parse(value) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export function save(key: string, data: unknown) {
  return Preferences.set({ key, value: JSON.stringify(data) })
}
