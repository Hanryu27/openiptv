package io.github.hanryu27.openiptv.core.data.db

import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamAccount
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val headersSerializer = MapSerializer(String.serializer(), String.serializer())

internal fun Map<String, String>.toHeadersJson(): String? =
    takeIf { it.isNotEmpty() }?.let { Json.encodeToString(headersSerializer, it) }

internal fun String?.toHeaders(): Map<String, String> =
    if (isNullOrEmpty()) {
        emptyMap()
    } else {
        runCatching { Json.decodeFromString(headersSerializer, this) }.getOrDefault(emptyMap())
    }

internal fun SourceEntity.toModel() =
    Source(
        id = id,
        type = SourceType.valueOf(type),
        name = name,
        location = location,
        userAgent = userAgent,
        referer = referer,
        refreshInterval = RefreshInterval.fromHours(refreshIntervalHours),
        lastRefreshAt = lastRefreshAt,
        lastError = ImportError.decode(lastError),
        username = username,
        credentialRef = credentialRef,
        outputFormat = XtreamFormat.fromExtension(outputFormat),
        account =
            accountStatus?.let {
                XtreamAccount(
                    status = it.ifEmpty { null },
                    expiresAt = accountExpiresAt,
                    isTrial = accountTrial,
                    maxConnections = accountMaxConnections,
                    allowedFormats = accountFormats.orEmpty().split(',').filter { f -> f.isNotEmpty() },
                    timezone = accountTimezone,
                )
            },
        epgUrl = epgUrl,
        detectedEpgUrls = detectedEpgUrls.orEmpty().lines().filter { it.isNotBlank() },
        epgRefreshedAt = epgRefreshedAt,
        epgError = ImportError.decode(epgError),
    )

internal fun SourceDraft.toEntity(id: Long = 0) =
    SourceEntity(
        id = id,
        type = type.name,
        name = name,
        location = location,
        userAgent = userAgent?.takeIf { it.isNotBlank() },
        referer = referer?.takeIf { it.isNotBlank() },
        refreshIntervalHours = refreshInterval.hours,
        username = username?.takeIf { it.isNotBlank() },
        outputFormat = outputFormat.extension,
        epgUrl = epgUrl?.takeIf { it.isNotBlank() },
    )

internal fun ChannelEntity.toModel() =
    Channel(
        id = id,
        sourceId = sourceId,
        streamUrl = streamUrl,
        name = name,
        number = number,
        tvgId = tvgId,
        tvgName = tvgName,
        logoUrl = logoUrl,
        groupTitle = groupTitle,
        sortIndex = sortIndex,
        catchupType = catchupType,
        catchupDays = catchupDays,
        catchupSource = catchupSource,
        headers = headersJson.toHeaders(),
        stableKey = stableKey,
        epgChannelId = epgChannelId,
        epgShiftMinutes = epgShiftMinutes,
    )

internal fun GroupRow.toModel() = ChannelGroup(sourceId, title, sortIndex, hidden, channelCount, videoCount)
