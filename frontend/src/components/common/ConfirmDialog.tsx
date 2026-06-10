import { useUiStore } from '@/store/uiStore'
import { cn } from '@/utils/cn'

const variantStyles = {
  danger: 'bg-red-600 hover:bg-red-500',
  warning: 'bg-amber-600 hover:bg-amber-500',
  default: 'bg-brand-600 hover:bg-brand-500',
} as const

/**
 * Global confirmation dialog driven by uiStore.
 * Mount once in Layout so any page can trigger confirmations.
 */
export default function ConfirmDialog() {
  const dialog = useUiStore((s) => s.confirmDialog)
  const closeConfirmDialog = useUiStore((s) => s.closeConfirmDialog)

  if (!dialog) return null

  const handleConfirm = () => {
    dialog.onConfirm()
    closeConfirmDialog()
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-4">
      <button
        type="button"
        className="absolute inset-0 bg-slate-900/40"
        onClick={closeConfirmDialog}
        aria-label="Close"
      />
      <div
        role="alertdialog"
        aria-labelledby="confirm-dialog-title"
        aria-describedby="confirm-dialog-message"
        className="relative w-full max-w-md bg-white border border-slate-200 rounded-xl shadow-xl p-4"
      >
        <h2 id="confirm-dialog-title" className="text-sm font-semibold text-slate-900">
          {dialog.title}
        </h2>
        <p id="confirm-dialog-message" className="text-sm text-slate-600 mt-2 whitespace-pre-line">
          {dialog.message}
        </p>
        <div className="flex items-center justify-end gap-3 mt-4">
          <button
            type="button"
            onClick={closeConfirmDialog}
            className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-100 text-sm transition-colors"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={handleConfirm}
            className={cn(
              'px-4 py-2 rounded-lg text-white text-sm font-medium transition-colors',
              variantStyles[dialog.variant],
            )}
          >
            {dialog.confirmLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
