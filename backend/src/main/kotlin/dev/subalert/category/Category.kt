package dev.subalert.category

import dev.subalert.user.AppUserPrincipal
import dev.subalert.web.ConflictException
import dev.subalert.web.NotFoundException
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Entity
@Table(name = "category")
class Category(
    @Column(name = "owner_id", nullable = false, updatable = false)
    var ownerId: Long,

    @Column(nullable = false)
    var name: String,

    @Column(nullable = false)
    var color: String = "#64748b",

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
)

interface CategoryRepository : JpaRepository<Category, Long> {
    fun findAllByOwnerIdOrderByNameAsc(ownerId: Long): List<Category>
    fun findByIdAndOwnerId(id: Long, ownerId: Long): Category?
    fun existsByOwnerIdAndNameIgnoreCase(ownerId: Long, name: String): Boolean
}

data class CategoryRequest(
    @field:NotBlank @field:Size(max = 100) val name: String,
    @field:Pattern(regexp = "#[0-9a-fA-F]{6}", message = "must be a hex colour like #22c55e") val color: String,
)

data class CategoryDto(val id: Long, val name: String, val color: String) {
    companion object {
        fun from(c: Category) = CategoryDto(c.id!!, c.name, c.color)
    }
}

@Service
class CategoryService(private val categories: CategoryRepository) {

    @Transactional(readOnly = true)
    fun list(ownerId: Long) = categories.findAllByOwnerIdOrderByNameAsc(ownerId).map(CategoryDto::from)

    @Transactional(readOnly = true)
    fun require(ownerId: Long, id: Long): Category =
        categories.findByIdAndOwnerId(id, ownerId) ?: throw NotFoundException("Category $id not found")

    @Transactional
    fun create(ownerId: Long, request: CategoryRequest): CategoryDto {
        val name = request.name.trim()
        if (categories.existsByOwnerIdAndNameIgnoreCase(ownerId, name)) {
            throw ConflictException("Category '$name' already exists")
        }
        return CategoryDto.from(categories.save(Category(ownerId, name, request.color.lowercase())))
    }

    @Transactional
    fun update(ownerId: Long, id: Long, request: CategoryRequest): CategoryDto {
        val category = require(ownerId, id)
        val name = request.name.trim()
        if (!category.name.equals(name, ignoreCase = true) && categories.existsByOwnerIdAndNameIgnoreCase(ownerId, name)) {
            throw ConflictException("Category '$name' already exists")
        }
        category.name = name
        category.color = request.color.lowercase()
        return CategoryDto.from(category)
    }

    /** Items in the deleted category become uncategorised (FK is ON DELETE SET NULL). */
    @Transactional
    fun delete(ownerId: Long, id: Long) {
        categories.delete(require(ownerId, id))
    }
}

@RestController
@RequestMapping("/api/categories")
class CategoryController(private val service: CategoryService) {

    @GetMapping
    fun list(@AuthenticationPrincipal user: AppUserPrincipal) = service.list(user.id)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@AuthenticationPrincipal user: AppUserPrincipal, @Valid @RequestBody request: CategoryRequest) =
        service.create(user.id, request)

    @PutMapping("/{id}")
    fun update(
        @AuthenticationPrincipal user: AppUserPrincipal,
        @PathVariable id: Long,
        @Valid @RequestBody request: CategoryRequest,
    ) = service.update(user.id, id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@AuthenticationPrincipal user: AppUserPrincipal, @PathVariable id: Long) = service.delete(user.id, id)
}
