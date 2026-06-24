package com.gts.smartfinance.common.domain.annotation

@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.BINARY)
annotation class Summary(val value: String)
