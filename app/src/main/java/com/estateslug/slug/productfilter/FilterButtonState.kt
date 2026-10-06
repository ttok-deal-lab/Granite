package com.estateslug.slug.productfilter

import androidx.compose.runtime.Composable

data class FilterButtonState(
    val isFilterSelected: Boolean,
    private val filterOptions: List<FilterOption>,
) {
    constructor(
        isFilterSelected: Boolean,
        filterOption: FilterOption,
    ) : this(
        isFilterSelected = isFilterSelected,
        filterOptions = listOf(filterOption)
    )

    val filterOption: FilterOption = filterOptions.first()

    @Composable
    fun getDisplayName(): String =
        if (filterOptions.size > 1)
            filterOption.getDisplayText() + " 외 ${filterOptions.size - 1}"
        else
            filterOption.getDisplayText()

    companion object {
        val defaultStateList = listOf(
            FilterButtonState(
                isFilterSelected = false,
                filterOption = ToggleFilterType.VERIFIED,
            ),
            FilterButtonState(
                isFilterSelected = false,
                filterOption = BuildingFilterType.APARTMENT,
            ),
            FilterButtonState(
                isFilterSelected = false,
                filterOption = AuctionStatusFilterType.NEW,
            ),
            FilterButtonState(
                isFilterSelected = false,
                filterOption = Price.Range(820_000_000, 820_000_000),
            ),
            FilterButtonState(
                isFilterSelected = false,
                filterOption = ToggleFilterType.FINISHED_PRODUCT,
            ),
        )
    }
}
