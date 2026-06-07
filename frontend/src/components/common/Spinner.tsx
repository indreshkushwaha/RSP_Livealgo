import { cn } from '@/utils/cn'

/**
 * Spinner — loading indicator.
 * Sizes: sm (16px), md (24px), lg (40px).
 * Used inline or centered via <Spinner centered />.
 */

interface SpinnerProps {
  size?: 'sm' | 'md' | 'lg'
  className?: string
  centered?: boolean
}

const SIZES = {
  sm: 'w-4 h-4 border-2',
  md: 'w-6 h-6 border-2',
  lg: 'w-10 h-10 border-[3px]',
}

export function Spinner({ size = 'md', className, centered }: SpinnerProps) {
  const spinner = (
    <div
      role="status"
      aria-label="Loading"
      className={cn(
        'rounded-full border-slate-700 border-t-brand-400 animate-spin',
        SIZES[size],
        className,
      )}
    />
  )

  if (centered) {
    return (
      <div className="flex items-center justify-center w-full py-12">
        {spinner}
      </div>
    )
  }

  return spinner
}
