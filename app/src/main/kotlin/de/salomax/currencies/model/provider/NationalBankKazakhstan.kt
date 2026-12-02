package de.salomax.currencies.model.provider

import android.content.Context
import com.github.kittinunf.fuel.Fuel
import com.github.kittinunf.fuel.core.FuelError
import com.github.kittinunf.fuel.core.ResponseDeserializable
import com.github.kittinunf.fuel.core.awaitResult
import com.github.kittinunf.result.Result
import de.salomax.currencies.R
import de.salomax.currencies.model.ApiProvider
import de.salomax.currencies.model.Currency
import de.salomax.currencies.model.ExchangeRates
import de.salomax.currencies.model.Timeline
import de.salomax.currencies.model.adapter.NationalBankKazakhstanRatesXmlParser
import java.io.InputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class NationalBankKazakhstan : ApiProvider.Api() {

    override val name = "National Bank of Kazakhstan"

    override fun descriptionShort(context: Context) =
        context.getText(R.string.api_nationalBankKazakhstan_descriptionShort)

    override fun getDescriptionLong(context: Context) =
        context.getText(R.string.api_nationalBankKazakhstan_descriptionFull)

    override fun descriptionUpdateInterval(context: Context) =
        context.getText(R.string.api_nationalBankKazakhstan_descriptionUpdateInterval)

    override fun descriptionHint(context: Context) =
        null

    override val baseUrl = "https://nationalbank.kz"

    override suspend fun getRates(
        context: Context?,
        date: LocalDate?
    ): Result<ExchangeRates, FuelError> {
        if (date == null) {
            return requestRates("$baseUrl/rss/rates_all.xml")
        }

        // The API returns an empty document on some public holidays. Look back for the latest
        // published rates, as other business-day-only providers in the app do.
        var lastResult: Result<ExchangeRates, FuelError>? = null
        for (daysAgo in 0L..7L) {
            val requestedDate = date.minusDays(daysAgo)
            val result = requestRates(
                "$baseUrl/rss/get_rates.cfm",
                listOf("fdate" to requestedDate.format(DATE_FORMATTER))
            )
            lastResult = result
            val rates = result.component1()
            if (rates?.success == true && rates.rates?.isNotEmpty() == true) {
                return result
            }
            if (result.component2() != null) {
                return result
            }
        }
        return lastResult ?: Result.error(FuelError.wrap(NoSuchElementException()))
    }

    private suspend fun requestRates(
        url: String,
        parameters: List<Pair<String, String>> = emptyList()
    ): Result<ExchangeRates, FuelError> =
        Fuel.get(url, parameters).awaitResult(
            object : ResponseDeserializable<ExchangeRates> {
                override fun deserialize(inputStream: InputStream): ExchangeRates =
                    NationalBankKazakhstanRatesXmlParser().parse(inputStream)
            }
        )

    // The bank offers no official API for date ranges, only a website chart page. Scraping it
    // would risk wrong data if the site changes, so timelines are not supported.
    override suspend fun getTimeline(
        context: Context?,
        base: Currency,
        symbol: Currency,
        startDate: LocalDate,
        endDate: LocalDate
    ): Result<Timeline, FuelError> {
        return Result.error(FuelError.wrap(Exception(context?.getString(R.string.error_unsupported_timeline))))
    }

    companion object {
        private val DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    }
}
