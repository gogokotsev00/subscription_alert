import { useState, type SubmitEvent } from 'react'
import { api, ApiError } from '../api/client'
import type { Category } from '../api/types'
import { useAsync } from '../lib/useAsync'

export function CategoriesPage() {
  const { data, error, reload } = useAsync(() => api.categories())
  const [editing, setEditing] = useState<Category | null>(null)
  const [name, setName] = useState('')
  const [color, setColor] = useState('#64748b')
  const [formError, setFormError] = useState<string>()

  function startEdit(category: Category | null) {
    setEditing(category)
    setName(category?.name ?? '')
    setColor(category?.color ?? '#64748b')
    setFormError(undefined)
  }

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    try {
      if (editing) await api.updateCategory(editing.id, name.trim(), color)
      else await api.createCategory(name.trim(), color)
      startEdit(null)
      reload()
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Saving failed')
    }
  }

  async function remove(category: Category) {
    if (!window.confirm(`Delete category "${category.name}"? Its entries become uncategorised.`)) return
    await api.deleteCategory(category.id)
    reload()
  }

  return (
    <div className="stack">
      <h1>Categories</h1>
      <form className="card inline-form" onSubmit={submit} aria-label="Category form">
        <input placeholder="Category name" value={name} onChange={(e) => setName(e.target.value)} required maxLength={60} />
        <input type="color" value={color} onChange={(e) => setColor(e.target.value)} aria-label="Colour" />
        <button type="submit">{editing ? 'Save' : 'Add category'}</button>
        {editing && (
          <button type="button" className="secondary" onClick={() => startEdit(null)}>
            Cancel
          </button>
        )}
        {formError && (
          <span className="error" role="alert">
            {formError}
          </span>
        )}
      </form>
      {error && <p className="error">Could not load: {error.message}</p>}
      <ul className="card plain">
        {data?.map((c) => (
          <li key={c.id} className="category-row">
            <span className="chip">
              <span className="chip-dot" style={{ background: c.color }} aria-hidden="true" />
              {c.name}
            </span>
            <span>
              <button className="link" onClick={() => startEdit(c)}>
                Edit
              </button>
              <button className="link danger" onClick={() => void remove(c)}>
                Delete
              </button>
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}
