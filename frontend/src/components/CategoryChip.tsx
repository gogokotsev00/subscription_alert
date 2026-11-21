import type { Category } from '../api/types'

export function CategoryChip({ category }: { category: Category | null }) {
  if (!category) return <span className="chip chip-none">Uncategorised</span>
  return (
    <span className="chip">
      <span className="chip-dot" style={{ background: category.color }} aria-hidden="true" />
      {category.name}
    </span>
  )
}
