package com.github.ichanzhar.rsql.example.web

import com.github.ichanzhar.rsql.jimmer.exception.JimmerRsqlSupportException
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class RsqlExceptionAdvice {

    @ExceptionHandler(JimmerRsqlSupportException::class)
    fun handleRsql(ex: JimmerRsqlSupportException): ResponseEntity<Map<String, String?>> =
        ResponseEntity.badRequest().body(mapOf("error" to ex.message))
}
