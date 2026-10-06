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
         * 필터 시트 4종(정렬·건물·경매·가격). 같은 시트를 다시 요청했을 때의 동작은 object 4개였을 때와 같다.
         * MainScreen(MainBottomSheetHost)은 collectAsStateWithLifecycle로 받은 값을 LaunchedEffect(bottomSheetType)의
         * 키로 쓰는데, 같은 시트의 Filter는 data class equals로 이전 값과 같아 키가 바뀌지 않는다(object는 같은 인스턴스라 같았다).
         * 시트를 닫으면 EMPTY가 요청되므로, EMPTY를 거친 뒤 다시 요청하면 키가 바뀌어 열린다.
         */
        data class Filter(val sheet: ProductFilterSheet) : HomeBottomSheetType
    }

    object EMPTY : MainBottomSheetType
}