import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { X } from 'lucide-react'
import { Spinner } from '@/components/common/Spinner'
import { useCreateRun } from '@/hooks/useRuns'
import { useStrategyConfig } from '@/hooks/useStrategyConfig'
import { useNearestSensexExpiry } from '@/hooks/useMarketData'
import type { ApiError, CreateRunRequest } from '@/types'
import { RUN_STRATEGY_NAME } from '@/types/enums'
import { cn } from '@/utils/cn'

const STRATEGIES = [
  { label: 'Phase Spread (SENSEX)', value: RUN_STRATEGY_NAME.PHASE_SPREAD, instrument: 'SENSEX', qtyPerLot: 20 },
  { label: 'Short Straddle (NIFTY)', value: RUN_STRATEGY_NAME.SHORT_STRADDLE, instrument: 'NIFTY', qtyPerLot: 50 },
] as const

const MARGIN_STORAGE_KEY = 'liveAlgo:lastMargin'

function getStoredMargin(): string {
  try {
    return localStorage.getItem(MARGIN_STORAGE_KEY) ?? '120000'
  } catch {
    return '120000'
  }
}

type FormState = {
  strategyName: string
  targetInstrument: string
  expiryDate: string
  maxLossLimit: string
  lotSize: string
  quantityPerLot: string
  margin: string
}

type FieldErrors = Partial<Record<keyof FormState, string>>

function defaultExpiryDate(): string {
  return ''
}

function validateForm(form: FormState): FieldErrors {
  const errors: FieldErrors = {}

  if (!form.strategyName.trim()) errors.strategyName = 'Strategy is required'
  if (!form.targetInstrument.trim()) errors.targetInstrument = 'Instrument is required'
  if (!form.expiryDate) {
    errors.expiryDate = 'Expiry date is required'
  } else if (!/^\d{4}-\d{2}-\d{2}$/.test(form.expiryDate)) {
    errors.expiryDate = 'Use YYYY-MM-DD format'
  }

  const maxLoss = Number(form.maxLossLimit)
  if (!form.maxLossLimit.trim() || Number.isNaN(maxLoss) || maxLoss <= 0) {
    errors.maxLossLimit = 'Stoploss must be greater than 0'
  }

  const lots = Number(form.lotSize)
  if (!form.lotSize.trim() || !Number.isInteger(lots) || lots <= 0) {
    errors.lotSize = 'Lot size must be a positive whole number'
  }

  const qty = Number(form.quantityPerLot)
  if (!form.quantityPerLot.trim() || !Number.isInteger(qty) || qty <= 0) {
    errors.quantityPerLot = 'Quantity per lot must be a positive whole number'
  }

  const margin = Number(form.margin)
  if (!form.margin.trim() || Number.isNaN(margin) || margin <= 0) {
    errors.margin = 'Margin must be greater than 0'
  }

  return errors
}

interface FieldProps {
  label: string
  hint?: string
  error?: string
  children: ReactNode
}

function fieldErrorProps(errors: FieldErrors, key: keyof FormState) {
  const message = errors[key]
  return message ? { error: message } : {}
}

function Field({ label, hint, error, children }: FieldProps) {
  return (
    <div className="space-y-1">
      <label className="block text-xs font-medium text-slate-600">{label}</label>
      {children}
      {error ? (
        <p className="text-[11px] text-red-600">{error}</p>
      ) : hint ? (
        <p className="text-[11px] text-slate-500">{hint}</p>
      ) : null}
    </div>
  )
}

const inputClass =
  'w-full px-3 py-2 rounded-lg bg-white border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-1 focus:ring-brand-500 focus:border-brand-500'

interface CreateRunModalProps {
  open: boolean
  onClose: () => void
  onCreated?: (runId: string) => void
}

export function CreateRunModal({ open, onClose, onCreated }: CreateRunModalProps) {
  const createMutation = useCreateRun()
  const { data: phaseSpreadConfig } = useStrategyConfig(RUN_STRATEGY_NAME.PHASE_SPREAD)
  const { data: nearestExpiry, isLoading: isExpiryLoading } = useNearestSensexExpiry(open)

  const [form, setForm] = useState<FormState>({
    strategyName: STRATEGIES[0].value,
    targetInstrument: STRATEGIES[0].instrument,
    expiryDate: defaultExpiryDate(),
    maxLossLimit: '10000',
    lotSize: '1',
    quantityPerLot: String(STRATEGIES[0].qtyPerLot),
    margin: getStoredMargin(),
  })
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const [touched, setTouched] = useState(false)

  useEffect(() => {
    if (!open) return
    setFieldErrors({})
    setServerError(null)
    setTouched(false)
    setForm({
      strategyName: STRATEGIES[0].value,
      targetInstrument: STRATEGIES[0].instrument,
      expiryDate: nearestExpiry?.expiryDate ?? defaultExpiryDate(),
      maxLossLimit: phaseSpreadConfig
        ? String(phaseSpreadConfig.stoplossAmount)
        : '10000',
      lotSize: '1',
      quantityPerLot: String(STRATEGIES[0].qtyPerLot),
      margin: getStoredMargin(),
    })
  }, [open, phaseSpreadConfig, nearestExpiry])

  useEffect(() => {
    if (nearestExpiry?.expiryDate) {
      setForm((prev) => ({ ...prev, expiryDate: nearestExpiry.expiryDate }))
    }
  }, [nearestExpiry])

  const liveErrors = useMemo(
    () => (touched ? validateForm(form) : {}),
    [form, touched],
  )
  const displayErrors = touched ? liveErrors : fieldErrors

  if (!open) return null

  const updateField = <K extends keyof FormState>(key: K, value: FormState[K]) => {
    setForm((prev) => ({ ...prev, [key]: value }))
    setServerError(null)
    if (!touched) setTouched(true)
  }

  const handleStrategyChange = (strategyName: string) => {
    const strategy = STRATEGIES.find((s) => s.value === strategyName)
    if (!strategy) return
    setForm((prev) => ({
      ...prev,
      strategyName: strategy.value,
      targetInstrument: strategy.instrument,
      quantityPerLot: String(strategy.qtyPerLot),
      maxLossLimit:
        strategy.value === RUN_STRATEGY_NAME.PHASE_SPREAD && phaseSpreadConfig
          ? String(phaseSpreadConfig.stoplossAmount)
          : prev.maxLossLimit,
    }))
    setServerError(null)
    if (!touched) setTouched(true)
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()

    const errors = validateForm(form)
    setFieldErrors(errors)
    setTouched(true)
    if (Object.keys(errors).length > 0) return

    const request: CreateRunRequest = {
      strategyName: form.strategyName,
      targetInstrument: form.targetInstrument,
      expiryDate: form.expiryDate,
      maxLossLimit: Number(form.maxLossLimit),
      lotSize: Number(form.lotSize),
      quantityPerLot: Number(form.quantityPerLot),
      margin: Number(form.margin),
    }

    setServerError(null)
    try {
      const created = await createMutation.mutateAsync(request)
      try {
        localStorage.setItem(MARGIN_STORAGE_KEY, form.margin)
      } catch {
        // ignore storage failures (e.g. private browsing mode)
      }
      onCreated?.(created.id)
      onClose()
    } catch (err) {
      const apiError = err as ApiError
      setServerError(apiError.detail ?? 'Failed to create run')
    }
  }

  const fieldBorder = (key: keyof FormState) =>
    cn(displayErrors[key] ? 'border-red-600' : 'border-slate-300')

  const hasValidationErrors = Object.keys(liveErrors).length > 0

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center p-4">
      <button
        type="button"
        className="absolute inset-0 bg-slate-900/40"
        onClick={onClose}
        aria-label="Close"
      />
      <div className="relative w-full max-w-lg bg-white border border-slate-300 rounded-xl shadow-xl max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between px-4 py-3 border-b border-slate-200">
          <div>
            <h2 className="text-sm font-semibold text-slate-900">New Run</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Configure run parameters and submit to the backend.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-slate-600 hover:text-slate-900 hover:bg-slate-100"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-4 space-y-4">
          <Field label="Strategy" {...fieldErrorProps(displayErrors, 'strategyName')}>
            <select
              value={form.strategyName}
              onChange={(e) => handleStrategyChange(e.target.value)}
              className={cn(inputClass, fieldBorder('strategyName'))}
            >
              {STRATEGIES.map((s) => (
                <option key={s.value} value={s.value}>{s.label}</option>
              ))}
            </select>
          </Field>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field label="Target Instrument" {...fieldErrorProps(displayErrors, 'targetInstrument')}>
              <input
                type="text"
                value={form.targetInstrument}
                onChange={(e) => updateField('targetInstrument', e.target.value)}
                className={cn(inputClass, fieldBorder('targetInstrument'))}
              />
            </Field>
            <Field label="Expiry Date" {...(nearestExpiry ? { hint: `${nearestExpiry.daysToExpiry} day(s) to expiry` } : {})} {...fieldErrorProps(displayErrors, 'expiryDate')}>
              {isExpiryLoading ? (
                <div className={cn(inputClass, 'border-slate-300 flex items-center gap-2')}>
                  <Spinner size="sm" />
                  <span className="text-slate-500 text-xs">Fetching expiry...</span>
                </div>
              ) : (
                <input
                  type="date"
                  value={form.expiryDate}
                  readOnly
                  className={cn(inputClass, fieldBorder('expiryDate'), 'cursor-not-allowed opacity-80')}
                />
              )}
            </Field>
          </div>

          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
            <Field
              label="Max Loss (₹)"
              hint="Stoploss limit for this run"
              {...fieldErrorProps(displayErrors, 'maxLossLimit')}
            >
              <input
                type="number"
                min={1}
                step={1}
                value={form.maxLossLimit}
                onChange={(e) => updateField('maxLossLimit', e.target.value)}
                className={cn(inputClass, fieldBorder('maxLossLimit'))}
              />
            </Field>
            <Field label="Lots" {...fieldErrorProps(displayErrors, 'lotSize')}>
              <input
                type="number"
                min={1}
                step={1}
                value={form.lotSize}
                onChange={(e) => updateField('lotSize', e.target.value)}
                className={cn(inputClass, fieldBorder('lotSize'))}
              />
            </Field>
            <Field label="Qty / Lot" {...fieldErrorProps(displayErrors, 'quantityPerLot')}>
              <input
                type="number"
                min={1}
                step={1}
                value={form.quantityPerLot}
                onChange={(e) => updateField('quantityPerLot', e.target.value)}
                className={cn(inputClass, fieldBorder('quantityPerLot'))}
              />
            </Field>
            <Field
              label="Margin (₹)"
              hint="Capital blocked for this run"
              {...fieldErrorProps(displayErrors, 'margin')}
            >
              <input
                type="number"
                min={1}
                step={1}
                value={form.margin}
                onChange={(e) => updateField('margin', e.target.value)}
                className={cn(inputClass, fieldBorder('margin'))}
              />
            </Field>
          </div>

          <p className="text-[11px] text-slate-500">
            Total quantity: {Number(form.lotSize) > 0 && Number(form.quantityPerLot) > 0
              ? Number(form.lotSize) * Number(form.quantityPerLot)
              : '—'} units
          </p>

          {serverError && (
            <p className="text-sm text-red-600">{serverError}</p>
          )}

          <div className="flex items-center justify-end gap-3 pt-2">
            <button
              type="button"
              onClick={onClose}
              disabled={createMutation.isPending}
              className="px-4 py-2 rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-100 text-sm transition-colors disabled:opacity-40"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={createMutation.isPending || (touched && hasValidationErrors)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
            >
              {createMutation.isPending ? <Spinner size="sm" /> : null}
              Create Run
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
