import { useState, type SubmitEvent } from 'react'
import { ApiError } from '../api/client'
import type { BillingCycle, Category, Item, ItemKind, ItemRequest } from '../api/types'

interface Props {
  kinds: ItemKind[]
  categories: Category[]
  initial?: Item
  onSubmit: (request: ItemRequest) => Promise<void>
  onCancel: () => void
}

const kindLabels: Record<ItemKind, string> = { INCOME: 'Income', BILL: 'Bill', SUBSCRIPTION: 'Subscription' }

function today(): string {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

export function ItemForm({ kinds, categories, initial, onSubmit, onCancel }: Props) {
  const [kind, setKind] = useState<ItemKind>(initial?.kind ?? kinds[0])
  const [name, setName] = useState(initial?.name ?? '')
  const [amount, setAmount] = useState(initial ? initial.amount.toFixed(2) : '')
  const [billingCycle, setBillingCycle] = useState<BillingCycle>(initial?.billingCycle ?? 'MONTHLY')
  const [startDate, setStartDate] = useState(initial?.startDate ?? today())
  const [expirationDate, setExpirationDate] = useState(initial?.expirationDate ?? '')
  const [categoryId, setCategoryId] = useState(initial?.category?.id.toString() ?? '')
  const [active, setActive] = useState(initial?.active ?? true)
  const [url, setUrl] = useState(initial?.url ?? '')
  const [notes, setNotes] = useState(initial?.notes ?? '')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string>()
  const [busy, setBusy] = useState(false)

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    const local: Record<string, string> = {}
    if (!/^\d+(\.\d{1,2})?$/.test(amount.trim())) local.amount = 'Enter an amount like 12.99'
    if (expirationDate && expirationDate <= startDate) local.expirationDate = 'Must be after the start / renewal date'
    setErrors(local)
    setFormError(undefined)
    if (Object.keys(local).length > 0) return

    setBusy(true)
    try {
      await onSubmit({
        kind,
        name: name.trim(),
        amount: amount.trim(),
        billingCycle,
        startDate,
        expirationDate: expirationDate || null,
        categoryId: categoryId ? Number(categoryId) : null,
        active,
        notes: notes.trim() || null,
        url: url.trim() || null,
      })
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors)
        setFormError(err.message)
      } else {
        setFormError('Saving failed')
      }
    } finally {
      setBusy(false)
    }
  }

  const fieldError = (field: string) =>
    errors[field] && (
      <span className="field-error" role="alert">
        {errors[field]}
      </span>
    )

  return (
    <form className="card form" onSubmit={submit} aria-label={initial ? 'Edit entry' : 'New entry'}>
      <h2>{initial ? `Edit ${initial.name}` : 'New entry'}</h2>
      <div className="form-grid">
        {kinds.length > 1 && (
          <label>
            Type
            <select value={kind} onChange={(e) => setKind(e.target.value as ItemKind)}>
              {kinds.map((k) => (
                <option key={k} value={k}>
                  {kindLabels[k]}
                </option>
              ))}
            </select>
          </label>
        )}
        <label>
          Name
          <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={100} />
          {fieldError('name')}
        </label>
        <label>
          Amount
          <input value={amount} onChange={(e) => setAmount(e.target.value)} inputMode="decimal" placeholder="0.00" required />
          {fieldError('amount')}
        </label>
        <label>
          Billing cycle
          <select value={billingCycle} onChange={(e) => setBillingCycle(e.target.value as BillingCycle)}>
            <option value="MONTHLY">Monthly</option>
            <option value="YEARLY">Yearly</option>
          </select>
        </label>
        <label>
          {kind === 'INCOME' ? 'First payday' : 'Renewal / first payment date'}
          <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} required />
          {fieldError('startDate')}
        </label>
        <label>
          Expiration date (optional)
          <input type="date" value={expirationDate} onChange={(e) => setExpirationDate(e.target.value)} />
          {fieldError('expirationDate')}
        </label>
        <label>
          Category
          <select value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
            <option value="">Uncategorised</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </label>
        <label>
          Website (optional)
          <input value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://" />
          {fieldError('url')}
        </label>
        <label className="wide">
          Notes
          <textarea value={notes} onChange={(e) => setNotes(e.target.value)} rows={2} maxLength={1000} />
        </label>
        <label className="checkbox">
          <input type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} /> Active
        </label>
      </div>
      {formError && (
        <p className="error" role="alert">
          {formError}
        </p>
      )}
      <div className="actions">
        <button type="submit" disabled={busy}>
          {busy ? 'Saving…' : 'Save'}
        </button>
        <button type="button" className="secondary" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}
