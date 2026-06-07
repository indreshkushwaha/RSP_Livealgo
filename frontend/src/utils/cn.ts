/**
 * cn() — class name utility combining clsx + tailwind-merge.
 *
 * Why both?
 *   clsx: conditionally joins class strings
 *   tailwind-merge: de-duplicates conflicting Tailwind classes
 *
 * Without tailwind-merge:
 *   cn('px-4', 'px-2') → 'px-4 px-2' (BOTH applied — last wins unpredictably)
 *
 * With tailwind-merge:
 *   cn('px-4', 'px-2') → 'px-2' (correct — last intentional value wins)
 *
 * Usage:
 *   <div className={cn('base-class', condition && 'conditional-class', props.className)} />
 */

import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

export function cn(...inputs: ClassValue[]): string {
  return twMerge(clsx(inputs))
}
