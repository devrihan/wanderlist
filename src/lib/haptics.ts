import { Capacitor } from '@capacitor/core'
import { Haptics, ImpactStyle, NotificationType } from '@capacitor/haptics'

const on = Capacitor.isNativePlatform()
export const tap = () => {
  if (on) Haptics.impact({ style: ImpactStyle.Light }).catch(() => {})
}
export const thud = () => {
  if (on) Haptics.impact({ style: ImpactStyle.Medium }).catch(() => {})
}
export const success = () => {
  if (on) Haptics.notification({ type: NotificationType.Success }).catch(() => {})
}
