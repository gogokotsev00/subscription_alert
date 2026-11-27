import { useState } from 'react'
import { api } from '../api/client'
import type { Category, Item, ItemKind } from '../api/types'
import { CategoryChip } from '../components/CategoryChip'
import { ItemForm } from '../components/ItemForm'
import { SensitiveMoney } from '../components/SensitiveMoney'
import { UrgencyBadge } from '../components/UrgencyBadge'
import { formatDate, formatMoney, urgencyClass } from '../lib/format'
import { useCurrency } from '../lib/session'
import { useAsync } from '../lib/useAsync'

interface Props {
  title: string
  kinds: ItemKind[]
}

type SortColumn = 'name' | 'amount' | 'nextPaymentDate'
type SortDirection = 'ascending' | 'descending'

/** List + create/edit/delete for one group of item kinds (subscriptions, or income & bills). */
export function ItemsPage({ title, kinds }: Props) {
  const currency = useCurrency()
  const [editing, setEditing] = useState<Item | 'new' | null>(null)
  const [sort, setSort] = useState<{ column: SortColumn; direction: SortDirection } | null>(null)
  const { data, error, reload } = useAsync<{ items: Item[]; categories: Category[] }>(
    async () => {
      const [items, categories] = await Promise.all([api.items(), api.categories()])
      return { items: items.filter((i) => kinds.includes(i.kind)), categories }
    },
    [kinds.join()],
  )

  async function remove(item: Item) {
    if (!window.confirm(`Delete "${item.name}"?`)) return
    await api.deleteItem(item.id)
    reload()
  }

  if (error) return <p className="error">Could not load: {error.message}</p>
  if (!data) return <p className="muted">Loading…</p>

  const monthlyTotal = data.items
    .filter((i) => i.active && i.kind !== 'INCOME')
    .reduce((sum, i) => sum + i.monthlyEquivalent, 0)

  const items = sort
    ? [...data.items].sort((a, b) => {
        let comparison: number
        if (sort.column === 'nextPaymentDate') {
          if (a.nextPaymentDate === null) return b.nextPaymentDate === null ? 0 : 1
          if (b.nextPaymentDate === null) return -1
          comparison = a.nextPaymentDate.localeCompare(b.nextPaymentDate)
        } else if (sort.column === 'amount') {
          comparison = a.amount - b.amount
        } else {
          comparison = a.name.localeCompare(b.name, undefined, { sensitivity: 'base' })
        }
        return sort.direction === 'ascending' ? comparison : -comparison
      })
    : data.items

  function sortHeader(column: SortColumn, label: string, className?: string) {
    const direction = sort?.column === column ? sort.direction : undefined
    return (
      <th className={className} aria-sort={direction}>
        <button
          className="table-sort"
          onClick={() =>
            setSort((current) => ({
              column,
              direction: current?.column === column && current.direction === 'ascending' ? 'descending' : 'ascending',
            }))
          }
        >
          {label} <span aria-hidden="true">{direction === 'ascending' ? '↑' : direction === 'descending' ? '↓' : '↕'}</span>
        </button>
      </th>
    )
  }

  return (
    <div className="stack">
      <div className="page-head">
        <h1>{title}</h1>
        {editing === null && <button onClick={() => setEditing('new')}>+ Add</button>}
      </div>

      {editing !== null && (
        <ItemForm
          key={editing === 'new' ? 'new' : editing.id}
          kinds={kinds}
          categories={data.categories}
          initial={editing === 'new' ? undefined : editing}
          onCancel={() => setEditing(null)}
          onSubmit={async (request) => {
            if (editing === 'new') await api.createItem(request)
            else await api.updateItem(editing.id, request)
            setEditing(null)
            reload()
          }}
        />
      )}

      {data.items.length === 0 ? (
        <p className="muted">Nothing here yet.</p>
      ) : (
        <div className="card table-wrap">
          <table className="table">
            <thead>
              <tr>
                {sortHeader('name', 'Name')}
                {kinds.length > 1 && <th>Type</th>}
                <th>Category</th>
                {sortHeader('amount', 'Amount', 'num')}
                <th>Cycle</th>
                {sortHeader('nextPaymentDate', 'Next payment')}
                <th>Expires</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id} className={`${urgencyClass(item.urgency)} ${item.active ? '' : 'inactive'}`}>
                  <td>
                    {item.url ? (
                      <a href={item.url} target="_blank" rel="noreferrer">
                        {item.name}
                      </a>
                    ) : (
                      item.name
                    )}
                    {!item.active && <span className="muted small"> (paused)</span>}
                  </td>
                  {kinds.length > 1 && <td>{item.kind === 'INCOME' ? 'Income' : 'Bill'}</td>}
                  <td>
                    <CategoryChip category={item.category} />
                  </td>
                  <td className="num">
                    {item.kind === 'INCOME' ? (
                      <SensitiveMoney amount={item.amount} currency={currency} />
                    ) : (
                      formatMoney(item.amount, currency)
                    )}
                    {item.billingCycle === 'YEARLY' && (
                      <div className="muted small">
                        ≈{' '}
                        {item.kind === 'INCOME' ? (
                          <SensitiveMoney amount={item.monthlyEquivalent} currency={currency} />
                        ) : (
                          formatMoney(item.monthlyEquivalent, currency)
                        )}
                        /mo
                      </div>
                    )}
                  </td>
                  <td>{item.billingCycle === 'MONTHLY' ? 'Monthly' : 'Yearly'}</td>
                  <td>
                    {item.nextPaymentDate ? (
                      <>
                        {formatDate(item.nextPaymentDate)}{' '}
                        {item.kind !== 'INCOME' && (
                          <UrgencyBadge urgency={item.urgency} daysUntil={item.daysUntilNextPayment} />
                        )}
                      </>
                    ) : (
                      <span className="muted">—</span>
                    )}
                  </td>
                  <td>
                    {item.expirationDate ? (
                      <span className={item.expiresSoon ? 'expiring' : undefined}>
                        {item.expiresSoon && '⌛ '}
                        {formatDate(item.expirationDate)}
                      </span>
                    ) : (
                      <span className="muted">—</span>
                    )}
                  </td>
                  <td className="row-actions">
                    <button className="link" onClick={() => setEditing(item)}>
                      Edit
                    </button>
                    <button className="link danger" onClick={() => void remove(item)}>
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {monthlyTotal > 0 && (
            <p className="muted small">Active expenses here cost on average {formatMoney(monthlyTotal, currency)} per month.</p>
          )}
        </div>
      )}
    </div>
  )
}
