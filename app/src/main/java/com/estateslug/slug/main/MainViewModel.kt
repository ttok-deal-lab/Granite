package com.estateslug.slug.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.estateslug.slug.productfilter.ProductFilterSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
) : ViewModel() {
    private val _isNeedToShowBottomSheet: MutableSharedFlow<MainBottomSheetType> =
        MutableSharedFlow()
    val isNeedToShowBottomSheet get() = _isNeedToShowBottomSheet.asSharedFlow()

    fun requestToShowBottomSheet(type: MainBottomSheetType) {
        viewModelScope.launch {
            _isNeedToShowBottomSheet.emit(type)
        }
    }
}

sealed interface MainBottomSheetType {
    sealed interface HomeBottomSheetType : MainBottomSheetType {
        object LocationSelect : HomeBottomSheetType

        /**
         * 필터 시트 4종(정렬·건물·경매·가격). data class라 같은 시트를 다시 요청하면 이전 값과 equals여서,
         * 지금처럼 EMPTY를 거쳐야 다시 열린다(object 4개였을 때와 같은 동작).
         */
        data class Filter(val sheet: ProductFilterSheet) : HomeBottomSheetType
    }

    object EMPTY : MainBottomSheetType
}