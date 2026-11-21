import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import type { Item } from '../api/types'
import { ItemForm } from './ItemForm'

const categories = [{ id: 3, name: 'Streaming', color: '#db2777' }]

describe('ItemForm', () => {
  it('submits a new yearly subscription', async () => {
    const onSubmit = vi.fn().mockResolvedValue(undefined)
    render(<ItemForm kinds={['SUBSCRIPTION']} categories={categories} onSubmit={onSubmit} onCancel={() => {}} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), ' Spotify ')
    await user.type(screen.getByLabelText('Amount'), '119.90')
    await user.selectOptions(screen.getByLabelText('Billing cycle'), 'YEARLY')
    await user.clear(screen.getByLabelText(/Renewal/))
    await user.type(screen.getByLabelText(/Renewal/), '2026-12-01')
    await user.type(screen.getByLabelText(/Expiration/), '2027-12-01')
    await user.selectOptions(screen.getByLabelText('Category'), '3')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(onSubmit).toHaveBeenCalledWith({
      kind: 'SUBSCRIPTION',
      name: 'Spotify',
      amount: '119.90',
      billingCycle: 'YEARLY',
      startDate: '2026-12-01',
      expirationDate: '2027-12-01',
      categoryId: 3,
      active: true,
      notes: null,
      url: null,
    })
  })

  it('validates amount and expiration date locally', async () => {
    const onSubmit = vi.fn()
    render(<ItemForm kinds={['BILL']} categories={[]} onSubmit={onSubmit} onCancel={() => {}} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), 'Rent')
    await user.type(screen.getByLabelText('Amount'), '12.345')
    await user.clear(screen.getByLabelText(/Renewal/))
    await user.type(screen.getByLabelText(/Renewal/), '2026-12-01')
    await user.type(screen.getByLabelText(/Expiration/), '2026-11-01')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(onSubmit).not.toHaveBeenCalled()
    expect(screen.getByText('Enter an amount like 12.99')).toBeInTheDocument()
    expect(screen.getByText('Must be after the start / renewal date')).toBeInTheDocument()
  })

  it('shows server-side field errors', async () => {
    const onSubmit = vi.fn().mockRejectedValue(new ApiError(400, 'Validation failed', { url: 'must be http(s)' }))
    render(<ItemForm kinds={['BILL']} categories={[]} onSubmit={onSubmit} onCancel={() => {}} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), 'Internet')
    await user.type(screen.getByLabelText('Amount'), '50')
    await user.type(screen.getByLabelText(/Website/), 'ftp://x')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('must be http(s)')).toBeInTheDocument()
    expect(screen.getByText('Validation failed')).toBeInTheDocument()
  })

  it('offers income/bill types and pre-fills when editing', async () => {
    const item = {
      id: 9,
      kind: 'INCOME',
      name: 'Salary',
      amount: 2000,
      billingCycle: 'MONTHLY',
      startDate: '2026-01-25',
      expirationDate: null,
      category: null,
      active: true,
      notes: null,
      url: null,
    } as unknown as Item
    const onSubmit = vi.fn().mockResolvedValue(undefined)
    render(<ItemForm kinds={['INCOME', 'BILL']} categories={[]} initial={item} onSubmit={onSubmit} onCancel={() => {}} />)

    expect(screen.getByLabelText('Type')).toHaveValue('INCOME')
    expect(screen.getByLabelText('Amount')).toHaveValue('2000.00')
    expect(screen.getByLabelText('First payday')).toHaveValue('2026-01-25')

    await userEvent.setup().click(screen.getByRole('button', { name: 'Save' }))
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ kind: 'INCOME', amount: '2000.00' }))
  })
})
