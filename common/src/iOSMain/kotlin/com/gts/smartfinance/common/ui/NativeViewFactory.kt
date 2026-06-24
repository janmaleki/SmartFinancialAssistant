package com.gts.smartfinance.common.ui

import com.gts.smartfinance.common.viewmodel.ISSPositionViewModel
import platform.UIKit.UIViewController

interface NativeViewFactory {
    fun createISSMapView(viewModel: ISSPositionViewModel): UIViewController
}