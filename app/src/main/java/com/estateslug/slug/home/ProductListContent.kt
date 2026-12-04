package com.estateslug.slug.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.estateslug.slug.R
import com.estateslug.slug.ui.component.ProductListError
import com.estateslug.slug.util.CursorPaginationState

/**
 * 페이지 목록 본문 — 첫 로딩(스켈레톤)·첫 조회 실패(다시 시도)·빈 목록·목록 4갈래. 홈·검색 결과·관심 탭 공통.
 * 화면마다 다른 것은 빈 목록 모양뿐이라 [emptyContent]로 받는다. 상단 바·필터 바는 호출하는 쪽이 이 위에 둔다
 */
@Composable
fun ProductListContent(
    paginationState: CursorPaginationState<ProductItemUiModel>,
    onItemClicked: (ProductItemUiModel) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    emptyContent: @Composable () -> Unit,
) {
    when {
        paginationState.isInitialLoading -> {
            ProductListSkeleton()
        }

        paginationState.isInitialError -> {
            ProductListError(
                title = stringResource(R.string.product_list_error_title),
                onRetry = onRetry,
            )
        }

        paginationState.isEmpty -> {
            emptyContent()
        }

        else -> {
            ProductList(
                uiModelList = paginationState.items,
                onItemClicked = onItemClicked,
                onLoadMore = onLoadMore,
                isLoadingMore = paginationState.isLoadingMore,
            )
        }
    }
}
