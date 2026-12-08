package com.tallerpro.app.domain.usecase

import com.tallerpro.app.domain.model.ContactInfo
import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.repository.ContactRepository
import javax.inject.Inject

class GetContactInfoUseCase @Inject constructor(private val repo: ContactRepository) {
    suspend operator fun invoke(): Outcome<ContactInfo> = repo.info()
}

class SendContactUseCase @Inject constructor(private val repo: ContactRepository) {
    suspend operator fun invoke(subject: String, message: String): Outcome<Unit> {
        if (subject.isBlank()) return Outcome.Failure(DataError.Validation("Escribe un asunto"))
        if (message.trim().length < 10) return Outcome.Failure(DataError.Validation("El mensaje debe tener al menos 10 caracteres"))
        return repo.send(subject.trim(), message.trim())
    }
}
