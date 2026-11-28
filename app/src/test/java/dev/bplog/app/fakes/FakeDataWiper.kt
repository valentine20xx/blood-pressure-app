package dev.bplog.app.fakes

import dev.bplog.app.domain.DataWiper
import dev.bplog.app.domain.util.DataError
import dev.bplog.app.domain.util.EmptyResult
import dev.bplog.app.domain.util.Result

class FakeDataWiper : DataWiper {
    var calls = 0
    var error: DataError.Local? = null

    override suspend fun wipeAll(): EmptyResult<DataError.Local> {
        calls++
        return error?.let { Result.Error(it) } ?: Result.Success(Unit)
    }
}
