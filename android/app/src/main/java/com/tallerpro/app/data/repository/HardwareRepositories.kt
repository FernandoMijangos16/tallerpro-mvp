package com.tallerpro.app.data.repository

import com.tallerpro.app.data.hardware.CameraXDataSource
import com.tallerpro.app.data.hardware.LocationDataSource
import com.tallerpro.app.data.hardware.SpeechDataSource
import com.tallerpro.app.domain.model.DataError
import com.tallerpro.app.domain.model.GeoPoint
import com.tallerpro.app.domain.model.Outcome
import com.tallerpro.app.domain.model.SpeechEvent
import com.tallerpro.app.domain.repository.CameraRepository
import com.tallerpro.app.domain.repository.LocationRepository
import com.tallerpro.app.domain.repository.PreviewTarget
import com.tallerpro.app.domain.repository.SpeechRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

// Implementaciones de los repositorios de hardware: traducen las fallas del dispositivo a DataError.Hardware.

class CameraRepositoryImpl @Inject constructor(private val camera: CameraXDataSource) : CameraRepository {
    override fun scanCodes(target: PreviewTarget): Flow<String> = camera.scanCodes(target)

    override suspend fun takePhoto(): Outcome<ByteArray> = try {
        Outcome.Success(camera.takePhoto())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failure(DataError.Hardware("No se pudo tomar la foto"))
    }
}

class LocationRepositoryImpl @Inject constructor(private val gps: LocationDataSource) : LocationRepository {
    override suspend fun currentLocation(): Outcome<GeoPoint> = try {
        if (!gps.hasPermission()) Outcome.Failure(DataError.Hardware("Sin permiso de ubicación"))
        else gps.current()?.let { Outcome.Success(it) } ?: Outcome.Failure(DataError.Hardware("No se pudo obtener la ubicación"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failure(DataError.Hardware("No se pudo obtener la ubicación"))
    }
}

class SpeechRepositoryImpl @Inject constructor(private val speech: SpeechDataSource) : SpeechRepository {
    override fun listen(): Flow<SpeechEvent> = speech.listen()
}
