package dev.subalert.forecast

import dev.subalert.item.RecurringItemRepository
import dev.subalert.user.AppUserPrincipal
import dev.subalert.user.UserService
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

@Service
class ForecastService(
    private val items: RecurringItemRepository,
    private val users: UserService,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    fun month(ownerId: Long, month: YearMonth?): MonthForecast {
        val user = users.get(ownerId)
        val today = LocalDate.now(clock.withZone(user.zoneId()))
        return ForecastCalculator.month(
            items.findAllByOwnerIdOrderByNameAsc(ownerId),
            month ?: YearMonth.from(today),
            today,
            user.alertThresholds(),
        )
    }

    @Transactional(readOnly = true)
    fun upcoming(ownerId: Long, days: Int): UpcomingPayments {
        val user = users.get(ownerId)
        val today = LocalDate.now(clock.withZone(user.zoneId()))
        return ForecastCalculator.upcoming(items.findAllByOwnerIdOrderByNameAsc(ownerId), today, days, user.alertThresholds())
    }
}

@RestController
@RequestMapping("/api")
class ForecastController(private val service: ForecastService) {

    /** @param month calendar month in `YYYY-MM` format; defaults to the current month in the user's time zone. */
    @GetMapping("/forecast")
    fun forecast(@AuthenticationPrincipal user: AppUserPrincipal, @RequestParam(required = false) month: YearMonth?) =
        service.month(user.id, month)

    @GetMapping("/upcoming")
    fun upcoming(
        @AuthenticationPrincipal user: AppUserPrincipal,
        @RequestParam(defaultValue = "30") @Min(0) @Max(366) days: Int,
    ) = service.upcoming(user.id, days)
}
