import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { CheckCircle2, RotateCcw, Save } from 'lucide-react'
import { Card } from '@/components/common/Card'
import { Spinner } from '@/components/common/Spinner'
import { useStrategyConfig, useUpdateStrategyConfig } from '@/hooks/useStrategyConfig'
import { DAY_OF_WEEK_VALUES } from '@/types/enums'
import type { ApiError, DayOfWeek, PhaseSpreadConfig } from '@/types'
import { cn } from '@/utils/cn'

const STRATEGY_TYPE = 'PHASE_SPREAD' as const

type FormState = {
  targetPremium: string
  premiumTolerance: string
  hedgeDistance: string
  maxAdjustments: string
  stoplossAmount: string
  targetProfitAmount: string
  entryDay: DayOfWeek
  entryTime: string
  exitDay: DayOfWeek
  exitTime: string
  trigger1: string
  trigger2: string
  trigger3: string
  trigger4: string
  finalTrigger: string
}

type FieldErrors = Partial<Record<keyof FormState, string>>

/** Normalise API time "15:00:00" → "15:00" for <input type="time">. */
function normaliseTime(value: string): string {
  const match = value.match(/^(\d{2}:\d{2})/)
  return match ? match[1] : value
}

function configToForm(config: PhaseSpreadConfig): FormState {
  return {
    targetPremium: String(config.targetPremium),
    premiumTolerance: String(config.premiumTolerance),
    hedgeDistance: String(config.hedgeDistance),
    maxAdjustments: String(config.maxAdjustments),
    stoplossAmount: String(config.stoplossAmount),
    targetProfitAmount: config.targetProfitAmount != null ? String(config.targetProfitAmount) : '',
    entryDay: config.entryDay,
    entryTime: normaliseTime(config.entryTime),
    exitDay: config.exitDay,
    exitTime: normaliseTime(config.exitTime),
    trigger1: String(config.triggers[0]),
    trigger2: String(config.triggers[1]),
    trigger3: String(config.triggers[2]),
    trigger4: String(config.triggers[3]),
    finalTrigger: String(config.finalTrigger),
  }
}

function formToRequest(form: FormState): PhaseSpreadConfig {
  return {
    targetPremium: Number(form.targetPremium),
    premiumTolerance: Number(form.premiumTolerance),
    hedgeDistance: Number(form.hedgeDistance),
    maxAdjustments: Number(form.maxAdjustments),
    stoplossAmount: Number(form.stoplossAmount),
    targetProfitAmount: form.targetProfitAmount.trim() ? Number(form.targetProfitAmount) : null,
    entryDay: form.entryDay,
    entryTime: form.entryTime,
    exitDay: form.exitDay,
    exitTime: form.exitTime,
    triggers: [
      Number(form.trigger1),
      Number(form.trigger2),
      Number(form.trigger3),
      Number(form.trigger4),
    ],
    finalTrigger: Number(form.finalTrigger),
  }
}

function parsePositiveInt(label: string, value: string): string | null {
  const trimmed = value.trim()
  if (!trimmed) return `${label} is required`
  if (!/^\d+$/.test(trimmed)) return `${label} must be a whole number`
  const n = Number(trimmed)
  if (n <= 0) return `${label} must be greater than 0`
  return null
}

function validateForm(form: FormState): FieldErrors {
  const errors: FieldErrors = {}

  const intFields: [keyof FormState, string][] = [
    ['targetPremium', 'Target Premium'],
    ['premiumTolerance', 'Premium Tolerance'],
    ['hedgeDistance', 'Hedge Distance'],
    ['maxAdjustments', 'Max Adjustments'],
    ['trigger1', 'Trigger 1'],
    ['trigger2', 'Trigger 2'],
    ['trigger3', 'Trigger 3'],
    ['trigger4', 'Trigger 4'],
    ['finalTrigger', 'Final Trigger'],
  ]

  for (const [key, label] of intFields) {
    const err = parsePositiveInt(label, form[key] as string)
    if (err) errors[key] = err
  }

  const stoploss = form.stoplossAmount.trim()
  if (!stoploss) {
    errors.stoplossAmount = 'Stoploss Amount is required'
  } else if (!/^\d+(\.\d{1,2})?$/.test(stoploss) || Number(stoploss) <= 0) {
    errors.stoplossAmount = 'Stoploss Amount must be a positive number'
  }

  const targetProfit = form.targetProfitAmount.trim()
  if (targetProfit && (!/^\d+(\.\d{1,2})?$/.test(targetProfit) || Number(targetProfit) <= 0)) {
    errors.targetProfitAmount = 'Target Profit must be a positive number'
  }

  if (!form.entryTime) errors.entryTime = 'Entry Time is required'
  if (!form.exitTime) errors.exitTime = 'Exit Time is required'

  const t1 = Number(form.trigger1)
  const t2 = Number(form.trigger2)
  const t3 = Number(form.trigger3)
  const t4 = Number(form.trigger4)
  const finalT = Number(form.finalTrigger)

  if (!errors.trigger1 && !errors.trigger2 && !errors.trigger3 && !errors.trigger4) {
    if (!(t1 < t2 && t2 < t3 && t3 < t4)) {
      errors.trigger4 = 'Triggers must be strictly ascending (T1 < T2 < T3 < T4)'
    }
  }

  if (!errors.finalTrigger && !errors.trigger4 && finalT <= t4) {
    errors.finalTrigger = `Final trigger must be greater than trigger 4 (${t4})`
  }

  return errors
}

interface FieldProps {
  label: string
  hint?: string | undefined
  error?: string | undefined
  children: ReactNode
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
  'w-full px-3 py-2 rounded-lg bg-white border border-slate-300 text-sm text-slate-900 placeholder:text-slate-500 focus:outline-none focus:ring-1 focus:ring-brand-500 focus:border-brand-500'

const selectClass =
  'w-full px-3 py-2 rounded-lg bg-white border border-slate-300 text-sm text-slate-900 focus:outline-none focus:ring-1 focus:ring-brand-500 focus:border-brand-500'

/**
 * Settings section for editing PHASE_SPREAD strategy defaults.
 * Maps to GET/PUT /api/v1/strategies/PHASE_SPREAD/config.
 */
export function StrategyDefaultsSection() {
  const { data: config, isLoading, isError, refetch } = useStrategyConfig(STRATEGY_TYPE)
  const updateMutation = useUpdateStrategyConfig(STRATEGY_TYPE)

  const [form, setForm] = useState<FormState | null>(null)
  const [savedSnapshot, setSavedSnapshot] = useState<FormState | null>(null)
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const [saveSuccess, setSaveSuccess] = useState(false)
  const [touched, setTouched] = useState(false)

  useEffect(() => {
    if (config) {
      const next = configToForm(config)
      setForm(next)
      setSavedSnapshot(next)
      setFieldErrors({})
      setTouched(false)
    }
  }, [config])

  useEffect(() => {
    if (!saveSuccess) return
    const timer = setTimeout(() => setSaveSuccess(false), 3000)
    return () => clearTimeout(timer)
  }, [saveSuccess])

  const liveErrors = useMemo(
    () => (form && touched ? validateForm(form) : {}),
    [form, touched],
  )

  const displayErrors = touched ? liveErrors : fieldErrors

  const updateField = <K extends keyof FormState>(key: K, value: FormState[K]) => {
    setForm((prev) => (prev ? { ...prev, [key]: value } : prev))
    setServerError(null)
    setSaveSuccess(false)
    if (!touched) setTouched(true)
  }

  const handleReset = () => {
    if (savedSnapshot) {
      setForm(savedSnapshot)
      setFieldErrors({})
      setServerError(null)
      setSaveSuccess(false)
      setTouched(false)
    }
  }

  const handleSave = async () => {
    if (!form) return

    const errors = validateForm(form)
    setFieldErrors(errors)
    setTouched(true)

    if (Object.keys(errors).length > 0) {
      setServerError('Please fix the highlighted fields before saving.')
      return
    }

    setServerError(null)
    try {
      await updateMutation.mutateAsync(formToRequest(form))
      setSavedSnapshot(form)
      setFieldErrors({})
      setTouched(false)
      setSaveSuccess(true)
    } catch (err) {
      const apiError = err as ApiError
      setServerError(apiError.detail ?? 'Failed to save configuration')
    }
  }

  const isDirty = form && savedSnapshot
    ? JSON.stringify(form) !== JSON.stringify(savedSnapshot)
    : false

  const hasValidationErrors = Object.keys(liveErrors).length > 0

  const fieldBorder = (key: keyof FormState) =>
    cn(
      displayErrors[key] ? 'border-red-600' : 'border-slate-300',
    )

  return (
    <Card>
      <Card.Header
        title="Phase Spread Defaults"
        subtitle="Your overrides apply to new runs. Existing runs keep their snapshot."
        action={
          isDirty ? (
            <span className="text-[11px] text-amber-600 font-medium">Unsaved changes</span>
          ) : null
        }
      />
      <Card.Body>
        {isLoading ? (
          <Spinner centered />
        ) : isError ? (
          <div className="text-center space-y-3 py-4">
            <p className="text-sm text-slate-600">Failed to load strategy configuration.</p>
            <button
              onClick={() => refetch()}
              className="text-xs text-brand-600 hover:text-brand-500"
            >
              Retry
            </button>
          </div>
        ) : form ? (
          <div className="space-y-6">
            <div>
              <h3 className="text-xs font-semibold text-slate-700 uppercase tracking-wide mb-3">
                Premium & Risk
              </h3>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <Field label="Target Premium" hint="Desired option premium (₹)" error={displayErrors.targetPremium}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={form.targetPremium}
                    onChange={(e) => updateField('targetPremium', e.target.value)}
                    className={cn(inputClass, fieldBorder('targetPremium'))}
                  />
                </Field>
                <Field label="Premium Tolerance" error={displayErrors.premiumTolerance}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={form.premiumTolerance}
                    onChange={(e) => updateField('premiumTolerance', e.target.value)}
                    className={cn(inputClass, fieldBorder('premiumTolerance'))}
                  />
                </Field>
                <Field label="Hedge Distance" error={displayErrors.hedgeDistance}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={form.hedgeDistance}
                    onChange={(e) => updateField('hedgeDistance', e.target.value)}
                    className={cn(inputClass, fieldBorder('hedgeDistance'))}
                  />
                </Field>
                <Field label="Max Adjustments" error={displayErrors.maxAdjustments}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={form.maxAdjustments}
                    onChange={(e) => updateField('maxAdjustments', e.target.value)}
                    className={cn(inputClass, fieldBorder('maxAdjustments'))}
                  />
                </Field>
                <Field label="Stoploss Amount" hint="Max loss before square-off (₹)" error={displayErrors.stoplossAmount}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    placeholder="e.g. 10000"
                    value={form.stoplossAmount}
                    onChange={(e) => updateField('stoplossAmount', e.target.value)}
                    className={cn(inputClass, fieldBorder('stoplossAmount'))}
                  />
                </Field>
                <Field label="Target Profit" hint="Square-off when profit reaches this (₹). Leave blank to disable." error={displayErrors.targetProfitAmount}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    placeholder="e.g. 5000 (optional)"
                    value={form.targetProfitAmount}
                    onChange={(e) => updateField('targetProfitAmount', e.target.value)}
                    className={cn(inputClass, fieldBorder('targetProfitAmount'))}
                  />
                </Field>
              </div>
            </div>

            <div>
              <h3 className="text-xs font-semibold text-slate-700 uppercase tracking-wide mb-3">
                Entry & Exit Schedule
              </h3>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <Field label="Entry Day">
                  <select
                    value={form.entryDay}
                    onChange={(e) => updateField('entryDay', e.target.value as DayOfWeek)}
                    className={selectClass + ' border-slate-300'}
                  >
                    {DAY_OF_WEEK_VALUES.map((day) => (
                      <option key={day} value={day}>{day}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Entry Time" error={displayErrors.entryTime}>
                  <input
                    type="time"
                    value={form.entryTime}
                    onChange={(e) => updateField('entryTime', e.target.value)}
                    className={cn(inputClass, fieldBorder('entryTime'))}
                  />
                </Field>
                <Field label="Exit Day">
                  <select
                    value={form.exitDay}
                    onChange={(e) => updateField('exitDay', e.target.value as DayOfWeek)}
                    className={selectClass + ' border-slate-300'}
                  >
                    {DAY_OF_WEEK_VALUES.map((day) => (
                      <option key={day} value={day}>{day}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Exit Time" error={displayErrors.exitTime}>
                  <input
                    type="time"
                    value={form.exitTime}
                    onChange={(e) => updateField('exitTime', e.target.value)}
                    className={cn(inputClass, fieldBorder('exitTime'))}
                  />
                </Field>
              </div>
            </div>

            <div hidden>
              <h3 className="text-xs font-semibold text-slate-700 uppercase tracking-wide mb-3">
                Phase Triggers
              </h3>
              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                {(['trigger1', 'trigger2', 'trigger3', 'trigger4'] as const).map((key, i) => (
                  <Field key={key} label={`Trigger ${i + 1}`} error={displayErrors[key]}>
                    <input
                      type="number"
                      min={1}
                      step={1}
                      value={form[key]}
                      onChange={(e) => updateField(key, e.target.value)}
                      className={cn(inputClass, fieldBorder(key))}
                    />
                  </Field>
                ))}
              </div>
              <div className="mt-3 max-w-xs">
                <Field label="Final Trigger" error={displayErrors.finalTrigger}>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={form.finalTrigger}
                    onChange={(e) => updateField('finalTrigger', e.target.value)}
                    className={cn(inputClass, fieldBorder('finalTrigger'))}
                  />
                </Field>
              </div>
            </div>

            {serverError && (
              <p className="text-sm text-red-600">{serverError}</p>
            )}
            {saveSuccess && (
              <div className="flex items-center gap-2 text-sm text-green-600">
                <CheckCircle2 className="w-4 h-4" />
                Configuration saved successfully.
              </div>
            )}

            <div className="flex items-center gap-3 pt-2">
              <button
                onClick={handleSave}
                disabled={updateMutation.isPending || !isDirty || (touched && hasValidationErrors)}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-500 text-white text-sm font-medium transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {updateMutation.isPending ? (
                  <Spinner size="sm" />
                ) : (
                  <Save className="w-4 h-4" />
                )}
                Save Defaults
              </button>
              <button
                onClick={handleReset}
                disabled={!isDirty || updateMutation.isPending}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-lg border border-slate-300 text-slate-700 hover:text-slate-900 hover:bg-slate-100 text-sm transition-colors disabled:opacity-40 disabled:cursor-not-allowed"
              >
                <RotateCcw className="w-4 h-4" />
                Reset
              </button>
            </div>
          </div>
        ) : null}
      </Card.Body>
    </Card>
  )
}
