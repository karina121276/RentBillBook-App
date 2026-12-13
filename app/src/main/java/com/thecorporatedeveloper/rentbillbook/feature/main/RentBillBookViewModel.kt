package com.thecorporatedeveloper.rentbillbook.feature.main

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupOperationProgress
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupProgressPhase
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteBackupReport
import com.thecorporatedeveloper.rentbillbook.core.backup.CompleteRestoreReport
import com.thecorporatedeveloper.rentbillbook.core.backup.RestoreMode
import com.thecorporatedeveloper.rentbillbook.core.backup.UnifiedBackupInspectionSummary
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationContract
import com.thecorporatedeveloper.rentbillbook.core.common.SharedPaymentIntake
import com.thecorporatedeveloper.rentbillbook.core.common.TenantCommunicationHelper
import com.thecorporatedeveloper.rentbillbook.core.common.WhatsAppPdfShareResult
import com.thecorporatedeveloper.rentbillbook.core.database.AuditLogEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillEntity
import com.thecorporatedeveloper.rentbillbook.core.database.BillLineItemEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DepositEntity
import com.thecorporatedeveloper.rentbillbook.core.database.DocumentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.LandlordEntity
import com.thecorporatedeveloper.rentbillbook.core.database.MeterReadingEntity
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentAllocationEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PaymentEntity
import com.thecorporatedeveloper.rentbillbook.core.database.PropertyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.RateHistoryEntity
import com.thecorporatedeveloper.rentbillbook.core.database.ReceiptEntity
import com.thecorporatedeveloper.rentbillbook.core.database.SyncQueueEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenancyReminderEntity
import com.thecorporatedeveloper.rentbillbook.core.database.TenantEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UnitEntity
import com.thecorporatedeveloper.rentbillbook.core.database.UserDeviceEntity
import com.thecorporatedeveloper.rentbillbook.core.firebase.DeviceRevokedException
import com.thecorporatedeveloper.rentbillbook.core.pdf.PdfExportService
import com.thecorporatedeveloper.rentbillbook.core.security.PinSecurityManager
import com.thecorporatedeveloper.rentbillbook.core.security.SecurityPreferences
import com.thecorporatedeveloper.rentbillbook.data.repository.BackupInspectionSummary
import com.thecorporatedeveloper.rentbillbook.data.repository.ClearDataResult
import com.thecorporatedeveloper.rentbillbook.data.repository.RentBillBookRepository
import com.thecorporatedeveloper.rentbillbook.domain.model.BillDeleteCheckResult
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkBillPreview
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkGenerationSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkUnitCreationResult
import com.thecorporatedeveloper.rentbillbook.domain.model.BulkUnitPreviewRow
import com.thecorporatedeveloper.rentbillbook.domain.model.DashboardSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.EntityDeleteImpact
import com.thecorporatedeveloper.rentbillbook.domain.model.FinancialReportSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.MonthlyCollectionReport
import com.thecorporatedeveloper.rentbillbook.domain.model.MonthlySplitReadingEntry
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncStateLabel
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.TenancyImpactSummary
import com.thecorporatedeveloper.rentbillbook.domain.model.TenantReportRow
import com.thecorporatedeveloper.rentbillbook.domain.model.UnitReportRow
import com.thecorporatedeveloper.rentbillbook.domain.model.YearlyCollectionReport
import com.thecorporatedeveloper.rentbillbook.domain.usecase.BillingEngine
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeDefaults
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class RentBillBookUiState(
    val landlord: LandlordEntity? = null,
    val devices: List<UserDeviceEntity> = emptyList(),
    val properties: List<PropertyEntity> = emptyList(),
    val units: List<UnitEntity> = emptyList(),
    val tenants: List<TenantEntity> = emptyList(),
    val tenancies: List<TenancyEntity> = emptyList(),
    val deposits: List<DepositEntity> = emptyList(),
    val rateHistory: List<RateHistoryEntity> = emptyList(),
    val meterReadings: List<MeterReadingEntity> = emptyList(),
    val bills: List<BillEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val allocations: List<PaymentAllocationEntity> = emptyList(),
    val receipts: List<ReceiptEntity> = emptyList(),
    val documents: List<DocumentEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val syncQueue: List<SyncQueueEntity> = emptyList(),
    val securityPrefs: SecurityPreferences = SecurityPreferences(),
    val dashboard: DashboardSummary = DashboardSummary(),
    val syncSummary: SyncSummary = SyncSummary(),
    val isSyncing: Boolean = false,
    val deviceRevoked: Boolean = false,
    val isInitialLoading: Boolean = false,
    val loadError: String? = null
)

class RentBillBookViewModel(
    val landlordId: String,
    val landlordDisplayName: String,
    val landlordEmail: String,
    val repository: RentBillBookRepository,
    val securityManager: PinSecurityManager,
    val pdfService: PdfExportService
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    private val _deviceRevoked = MutableStateFlow(false)
    private val _reloadGeneration = MutableStateFlow(0)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _backupProgress = MutableStateFlow(BackupOperationProgress())
    val backupProgress: StateFlow<BackupOperationProgress> = _backupProgress.asStateFlow()

    private val _latestBackupReport = MutableStateFlow<CompleteBackupReport?>(null)
    val latestBackupReport: StateFlow<CompleteBackupReport?> = _latestBackupReport.asStateFlow()

    private val _latestRestoreReport = MutableStateFlow<CompleteRestoreReport?>(null)
    val latestRestoreReport: StateFlow<CompleteRestoreReport?> = _latestRestoreReport.asStateFlow()

    private val _pendingSharedPaymentIntake = MutableStateFlow<SharedPaymentIntake?>(null)
    val pendingSharedPaymentIntake: StateFlow<SharedPaymentIntake?> = _pendingSharedPaymentIntake.asStateFlow()

    fun setPendingSharedPaymentIntake(intake: SharedPaymentIntake?) {
        _pendingSharedPaymentIntake.value = intake
    }

    fun clearPendingSharedPaymentIntake() {
        _pendingSharedPaymentIntake.value = null
    }

    private val corePart1 = combine(
        repository.observeLandlord(landlordId),
        repository.observeDevices(landlordId),
        repository.observeProperties(landlordId),
        repository.observeUnits(landlordId),
        repository.observeTenants(landlordId)
    ) { landlord, devices, properties, units, tenants ->
        CorePart1(landlord, devices, properties, units, tenants)
    }

    private val corePart2 = combine(
        repository.observeTenancies(landlordId),
        repository.observeDeposits(landlordId),
        repository.observeRateHistory(landlordId),
        repository.observeMeterReadings(landlordId),
        repository.observeBills(landlordId)
    ) { tenancies, deposits, rates, readings, bills ->
        CorePart2(tenancies, deposits, rates, readings, bills)
    }

    private val corePart3 = combine(
        repository.observePayments(landlordId),
        repository.observeAllocations(landlordId),
        repository.observeReceipts(landlordId),
        repository.observeDocuments(landlordId),
        repository.observeNotifications(landlordId)
    ) { payments, allocations, receipts, docs, notifications ->
        CorePart3(payments, allocations, receipts, docs, notifications)
    }

    private val corePart4 = combine(
        repository.observeAuditLogs(landlordId),
        repository.observeSyncQueue(landlordId),
        securityManager.preferencesFlow,
        _isSyncing,
        _deviceRevoked
    ) { audits, queue, prefs, syncing, revoked ->
        CorePart4(audits, queue, prefs, syncing, revoked)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<RentBillBookUiState> = _reloadGeneration.flatMapLatest {
        combine(
            corePart1, corePart2, corePart3, corePart4
        ) { p1, p2, p3, p4 ->
            val currentMonth = DateUtils.currentYearMonth()
            val collectedThisMonth = p3.payments
                .filter {
                    it.paymentDate.startsWith(currentMonth) &&
                        (it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING")
                }
                .sumOf { it.amountPaise }
            val totalOutstanding = BillingEngine.computeTenantOutstandingPaise(p2.bills, p3.allocations)
            val occupiedCount = p1.units.count { it.occupancyStatus == "OCCUPIED" }

            val visibleNotifications = NotificationContract.filterVisibleNotifications(
                notifications = p3.notifications,
                bills = p2.bills,
                allocations = p3.allocations,
                payments = p3.payments
            )
            val dashboard = DashboardSummary(
                totalProperties = p1.properties.size,
                totalUnits = p1.units.size,
                occupiedUnits = occupiedCount,
                vacantUnits = maxOf(0, p1.units.size - occupiedCount),
                collectedThisMonthPaise = collectedThisMonth,
                totalOutstandingPaise = totalOutstanding,
                unreadNotifications = visibleNotifications.count { !it.isRead }
            )

            val pending = p4.queue.count { it.syncStatus == "PENDING_SYNC" }
            val failed = p4.queue.count { it.syncStatus == "SYNC_FAILED" }
            val attention = p4.queue.count { it.syncStatus == "NEEDS_ATTENTION" }
            val autoSyncOn = p4.prefs.autoSyncEnabled
            // When Auto Sync is OFF, completely suppress pending/failed/conflict counts and sync errors
            val visiblePendingCount = if (!autoSyncOn) 0 else pending
            val visibleFailedCount = if (!autoSyncOn) 0 else failed
            val visibleAttentionCount = if (!autoSyncOn) 0 else attention
            val lastErr = when {
                !autoSyncOn -> null
                visibleAttentionCount > 0 -> p4.queue.lastOrNull {
                    it.syncStatus == "NEEDS_ATTENTION" && !it.lastError.isNullOrBlank()
                }?.lastError
                visibleFailedCount > 0 -> p4.queue.lastOrNull {
                    it.syncStatus == "SYNC_FAILED" && !it.lastError.isNullOrBlank()
                }?.lastError
                else -> null
            }
            val syncStateLabel = when {
                !autoSyncOn -> SyncStateLabel.SYNC_PAUSED
                visibleAttentionCount > 0 -> SyncStateLabel.NEEDS_ATTENTION
                visibleFailedCount > 0 -> SyncStateLabel.SYNC_FAILED
                visiblePendingCount > 0 -> SyncStateLabel.PENDING_SYNC
                else -> SyncStateLabel.SYNCED
            }
            val currentDev = p1.devices.firstOrNull { it.deviceId == p4.prefs.deviceId }

            RentBillBookUiState(
                landlord = p1.landlord,
                devices = p1.devices,
                properties = p1.properties,
                units = p1.units,
                tenants = p1.tenants,
                tenancies = p2.tenancies,
                deposits = p2.deposits,
                rateHistory = p2.rates,
                meterReadings = p2.readings,
                bills = p2.bills,
                payments = p3.payments,
                allocations = p3.allocations,
                receipts = p3.receipts,
                documents = p3.docs,
                notifications = visibleNotifications,
                auditLogs = p4.audits,
                syncQueue = p4.queue,
                securityPrefs = p4.prefs,
                dashboard = dashboard,
                syncSummary = SyncSummary(
                    state = syncStateLabel,
                    autoSyncEnabled = autoSyncOn,
                    pendingCount = visiblePendingCount,
                    failedCount = visibleFailedCount,
                    attentionCount = visibleAttentionCount,
                    lastSyncEpochMs = currentDev?.lastSuccessfulSyncAt ?: 0L,
                    lastError = lastErr
                ),
                isSyncing = p4.syncing,
                deviceRevoked = p4.revoked,
                isInitialLoading = false,
                loadError = null
            )
        }.catch { err ->
            emit(
                RentBillBookUiState(
                    isInitialLoading = false,
                    loadError = err.message ?: "Unable to load RentBillBook records."
                )
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RentBillBookUiState(isInitialLoading = true)
    )

    fun retryDataLoad() {
        _reloadGeneration.value += 1
    }

    init {
        viewModelScope.launch {
            repository.ensureLandlordProfileAndDevice(landlordId, landlordDisplayName, landlordEmail)
            if (securityManager.isAutoSyncEnabled()) {
                triggerSync()
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    fun setAutoSyncEnabled(enabled: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.setAutoSyncEnabled(landlordId, enabled)
            if (enabled) {
                triggerSync(showFeedback = false)
            }
            onDone()
        }
    }

    fun triggerSync(
        showFeedback: Boolean = false,
        allowWhenAutoSyncDisabled: Boolean = false
    ) {
        viewModelScope.launch {
            if (_isSyncing.value) return@launch
            if (!allowWhenAutoSyncDisabled && !securityManager.isAutoSyncEnabled()) {
                return@launch
            }
            _isSyncing.value = true
            val currentState = uiState.value
            val needsRepairPass = (showFeedback || allowWhenAutoSyncDisabled) && (
                currentState.syncSummary.attentionCount > 0 ||
                    currentState.payments.any { it.syncStatus != "SYNCED" }
                )
            val res = withContext(Dispatchers.IO) {
                if (needsRepairPass) {
                    repository.repairAndReconcilePaymentSync(
                        landlordId = landlordId,
                        allowWhenAutoSyncDisabled = allowWhenAutoSyncDisabled
                    )
                } else {
                    repository.syncNow(
                        landlordId = landlordId,
                        allowWhenAutoSyncDisabled = allowWhenAutoSyncDisabled
                    )
                }
            }
            _isSyncing.value = false
            res.onSuccess {
                if (showFeedback) {
                    val summary = uiState.value.syncSummary
                    when {
                        summary.attentionCount > 0 -> {
                            val reason = summary.lastError?.takeIf { it.isNotBlank() }
                                ?: "Please review conflicting sync items."
                            showMessage("Sync attention required (${summary.attentionCount}): $reason")
                        }
                        summary.failedCount > 0 -> {
                            val reason = summary.lastError?.takeIf { it.isNotBlank() }
                                ?: "check your internet connection and retry."
                            showMessage("Sync incomplete (${summary.failedCount} failed): $reason")
                        }
                        summary.pendingCount > 0 && summary.autoSyncEnabled -> {
                            showMessage("Sync in progress (${summary.pendingCount} pending).")
                        }
                        else -> {
                            showMessage("Synced with cloud.")
                        }
                    }
                }
            }.onFailure { err ->
                if (err is DeviceRevokedException) {
                    _deviceRevoked.value = true
                    showMessage(err.message ?: "Device access revoked.")
                } else if (showFeedback) {
                    showMessage(err.localizedMessage ?: "Sync failed. Please check your connection.")
                }
            }
        }
    }

    fun saveProperty(
        propertyId: String?,
        name: String,
        address: String,
        type: String = "Residential Building",
        totalUnits: Int = 0,
        floors: Int? = null,
        photoPath: String?,
        notes: String?,
        defaultElectricityRatePaise: Long = 0L,
        rateEffectiveFrom: String = DateUtils.todayIso(),
        onDone: (Result<PropertyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.saveProperty(
                landlordId = landlordId,
                propertyId = propertyId,
                name = name,
                address = address,
                propertyType = type,
                totalUnits = totalUnits,
                floorCount = floors,
                photoPath = photoPath,
                notes = notes,
                defaultElectricityRatePaise = defaultElectricityRatePaise,
                rateEffectiveFrom = rateEffectiveFrom
            )
            onDone(res)
        }
    }

    fun getPropertyDeleteImpact(propertyId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getPropertyDeleteImpact(landlordId, propertyId))
        }
    }

    fun deleteOrArchiveProperty(propertyId: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onDone(repository.deleteOrArchiveProperty(landlordId, propertyId))
        }
    }

    fun saveUnit(
        unitId: String?,
        propertyId: String,
        unitName: String,
        unitType: String,
        floor: String? = null,
        monthlyRentPaise: Long,
        electricityRatePaise: Long = 0L,
        meterApplicable: Boolean = true,
        meterNumber: String? = null,
        notes: String?,
        onDone: (Result<UnitEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.saveUnit(
                landlordId, unitId, propertyId, unitName, unitType, floor,
                monthlyRentPaise, electricityRatePaise, meterApplicable, meterNumber, notes
            )
            onDone(res)
        }
    }

    fun bulkCreateUnits(
        propertyId: String,
        items: List<BulkUnitPreviewRow>,
        notes: String? = null,
        onDone: (Result<BulkUnitCreationResult>) -> Unit
    ) {
        viewModelScope.launch {
            onDone(repository.bulkCreateUnits(landlordId, propertyId, items, notes))
        }
    }

    fun getUnitDeleteImpact(unitId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getUnitDeleteImpact(landlordId, unitId))
        }
    }

    fun deleteOrArchiveUnit(unitId: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onDone(repository.deleteOrArchiveUnit(landlordId, unitId))
        }
    }

    fun saveTenant(
        tenantId: String?,
        fullName: String,
        mobile: String,
        tenantType: String = "INDIVIDUAL",
        memberCount: Int = 1,
        photoPath: String?,
        notes: String?,
        onDone: (Result<TenantEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.saveTenant(landlordId, tenantId, fullName, mobile, tenantType, memberCount, photoPath, notes)
            onDone(res)
        }
    }

    fun bulkCreateTenants(
        rows: List<com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantRowInput>,
        onDone: (Result<com.thecorporatedeveloper.rentbillbook.domain.model.BulkTenantCreationResult>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.bulkCreateTenants(landlordId, rows)
            onDone(res)
        }
    }

    fun getTenantDeleteImpact(tenantId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getTenantDeleteImpact(landlordId, tenantId))
        }
    }

    fun deleteOrArchiveTenant(tenantId: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onDone(repository.deleteOrArchiveTenant(landlordId, tenantId))
        }
    }

    fun createTenancy(
        propertyId: String,
        unitId: String,
        tenantId: String,
        moveInDate: String,
        monthlyRentPaise: Long,
        electricityRatePaise: Long,
        initialMeterReading: Long,
        depositAmountPaise: Long,
        depositReceivedDate: String?,
        notes: String? = null,
        depositStatus: String = if (depositAmountPaise > 0L) "PAID" else "UNPAID",
        onDone: (Result<TenancyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.createTenancy(
                landlordId = landlordId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                moveInDate = moveInDate,
                monthlyRentPaise = monthlyRentPaise,
                electricityRatePaise = electricityRatePaise,
                initialMeterReading = initialMeterReading,
                depositAmountPaise = depositAmountPaise,
                depositReceivedDate = depositReceivedDate,
                notes = notes,
                depositStatus = depositStatus
            )
            onDone(res)
        }
    }

    fun updateTenancy(
        tenancyId: String,
        newPropertyId: String,
        newUnitId: String,
        moveInDate: String,
        monthlyRentPaise: Long,
        electricityRatePaise: Long,
        initialMeterReading: Long,
        depositAmountPaise: Long,
        depositReceivedDate: String?,
        notes: String?,
        reassignWithHistoryMode: Boolean = false,
        depositStatus: String = if (depositAmountPaise > 0L) "PAID" else "UNPAID",
        onDone: (Result<TenancyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateTenancy(
                landlordId = landlordId,
                tenancyId = tenancyId,
                newPropertyId = newPropertyId,
                newUnitId = newUnitId,
                moveInDate = moveInDate,
                monthlyRentPaise = monthlyRentPaise,
                electricityRatePaise = electricityRatePaise,
                initialMeterReading = initialMeterReading,
                depositAmountPaise = depositAmountPaise,
                depositReceivedDate = depositReceivedDate,
                notes = notes,
                reassignWithHistoryMode = reassignWithHistoryMode,
                depositStatus = depositStatus
            )
            onDone(res)
        }
    }

    fun updateTenancyMoveOutDate(
        tenancyId: String,
        newMoveOutDate: String,
        notes: String? = null,
        onDone: (Result<TenancyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateTenancyMoveOutDate(landlordId, tenancyId, newMoveOutDate, notes)
            onDone(res)
        }
    }

    fun deleteTenancySafely(
        tenancyId: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.deleteTenancySafely(landlordId, tenancyId)
            onDone(res)
        }
    }

    fun getTenancyImpactSummary(tenancyId: String, onResult: (TenancyImpactSummary?) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getTenancyImpactSummary(landlordId, tenancyId))
        }
    }

    fun correctTenancyTenantAssignment(
        tenancyId: String,
        newTenantId: String,
        reason: String,
        onDone: (Result<TenancyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            onDone(repository.correctTenancyTenantAssignment(landlordId, tenancyId, newTenantId, reason))
        }
    }

    fun transferTenancyToAnotherRoom(
        tenancyId: String,
        targetPropertyId: String,
        targetUnitId: String,
        reason: String,
        onDone: (Result<TenancyEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val currentState = uiState.value
            val existingTenancy = currentState.tenancies.firstOrNull { it.tenancyId == tenancyId }
            val targetUnit = currentState.units.firstOrNull { it.unitId == targetUnitId }
            val moveInDate = existingTenancy?.moveInDate ?: DateUtils.todayIso()
            val rentPaise = targetUnit?.monthlyRentPaise?.takeIf { it > 0L }
                ?: existingTenancy?.monthlyRentPaise
                ?: 0L
            val initialReading = existingTenancy?.initialMeterReading ?: 0L
            onDone(
                repository.transferTenancyToAnotherRoom(
                    landlordId = landlordId,
                    tenancyId = tenancyId,
                    targetPropertyId = targetPropertyId,
                    targetUnitId = targetUnitId,
                    moveInDate = moveInDate,
                    monthlyRentPaise = rentPaise,
                    initialMeterReading = initialReading,
                    reason = reason
                )
            )
        }
    }

    fun removeIncorrectTenancy(
        tenancyId: String,
        reason: String,
        reversePaymentsFirst: Boolean,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            onDone(
                repository.removeIncorrectTenancy(
                    landlordId = landlordId,
                    tenancyId = tenancyId,
                    reverseAndRemoveFinancials = reversePaymentsFirst,
                    reason = reason
                )
            )
        }
    }

    fun tenancyLinkSummary(tenancyId: String): com.thecorporatedeveloper.rentbillbook.data.repository.TenancyLinkSummary {
        val s = uiState.value
        val bills = s.bills.filter { it.tenancyId == tenancyId }
        val billIds = bills.map { it.billId }.toSet()
        val payments = if (billIds.isEmpty()) 0 else s.payments.count { it.billId in billIds }
        val readings = s.meterReadings.count { it.tenancyId == tenancyId }
        val deposits = s.deposits.count { it.tenancyId == tenancyId }
        return com.thecorporatedeveloper.rentbillbook.data.repository.TenancyLinkSummary(
            billCount = bills.size,
            paymentCount = payments,
            readingCount = readings,
            depositCount = deposits
        )
    }

    fun completeMoveOut(
        tenancyId: String,
        moveOutDate: String,
        finalMeterReading: Long?,
        refundAmountPaise: Long,
        refundDate: String,
        generateFinalBill: Boolean,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.completeMoveOut(
                landlordId, tenancyId, moveOutDate, finalMeterReading, refundAmountPaise, refundDate, generateFinalBill
            )
            onDone(res)
        }
    }

    fun saveElectricityRate(
        propertyId: String,
        unitId: String?,
        amountPaise: Long,
        effectiveFrom: String,
        onDone: (Result<RateHistoryEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.saveElectricityRate(landlordId, propertyId, unitId, amountPaise, effectiveFrom)
            onDone(res)
        }
    }

    fun recordMeterReading(
        propertyId: String,
        unitId: String,
        currentReading: Long,
        readingDate: String,
        photoDocumentId: String?,
        allowMeterReset: Boolean,
        onDone: (Result<MeterReadingEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.recordMeterReading(
                landlordId, propertyId, unitId, currentReading, readingDate, photoDocumentId, allowMeterReset
            )
            onDone(res)
        }
    }

    fun recordMeterReadingForPeriod(
        propertyId: String,
        unitId: String,
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        currentReading: Long,
        readingDate: String,
        photoDocumentId: String? = null,
        allowMeterReset: Boolean = false,
        onDone: (Result<MeterReadingEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.recordMeterReadingForPeriod(
                landlordId = landlordId,
                propertyId = propertyId,
                unitId = unitId,
                tenancyId = tenancyId,
                periodStart = periodStart,
                periodEnd = periodEnd,
                currentReading = currentReading,
                readingDate = readingDate,
                photoDocumentId = photoDocumentId,
                allowMeterReset = allowMeterReset
            )
            onDone(res)
        }
    }

    fun recordMeterReadingForPeriodWithPhoto(
        propertyId: String,
        unitId: String,
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        currentReading: Long,
        readingDate: String,
        allowMeterReset: Boolean,
        photoUriString: String?,
        photoFileName: String?,
        photoMimeType: String?,
        photoFileSize: Long,
        onDone: (Result<MeterReadingEntity>) -> Unit
    ) {
        viewModelScope.launch {
            var docId: String? = null
            if (!photoUriString.isNullOrBlank()) {
                val docRes = repository.saveDocument(
                    landlordId = landlordId,
                    documentType = "METER_PHOTO",
                    fileName = photoFileName ?: "meter_${periodStart}.jpg",
                    localUriOrPath = photoUriString,
                    mimeType = photoMimeType ?: "image/jpeg",
                    fileSize = maxOf(1L, photoFileSize),
                    propertyId = propertyId,
                    unitId = unitId,
                    tenancyId = tenancyId
                )
                docId = docRes.getOrNull()?.documentId
            }
            val res = repository.recordMeterReadingForPeriod(
                landlordId = landlordId,
                propertyId = propertyId,
                unitId = unitId,
                tenancyId = tenancyId,
                periodStart = periodStart,
                periodEnd = periodEnd,
                currentReading = currentReading,
                readingDate = readingDate,
                photoDocumentId = docId,
                allowMeterReset = allowMeterReset
            )
            onDone(res)
        }
    }

    fun updateMeterReading(
        readingId: String,
        newCurrentReading: Long,
        newReadingDate: String,
        allowMeterReset: Boolean,
        newPhotoDocumentId: String? = null,
        onDone: (Result<MeterReadingEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateMeterReading(
                landlordId = landlordId,
                readingId = readingId,
                newCurrentReading = newCurrentReading,
                newReadingDate = newReadingDate,
                allowMeterReset = allowMeterReset,
                newPhotoDocumentId = newPhotoDocumentId
            )
            onDone(res)
        }
    }

    fun deleteMeterReading(
        readingId: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.deleteMeterReading(landlordId, readingId)
            onDone(res)
        }
    }

    fun generateIndividualBill(
        tenancyId: String,
        yearMonth: String,
        onDone: (Result<BillEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.generateIndividualBill(landlordId, tenancyId, yearMonth)
            onDone(res)
        }
    }

    fun generateIndividualBillForPeriod(
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        onDone: (Result<BillEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.generateIndividualBillForPeriod(landlordId, tenancyId, periodStart, periodEnd)
            onDone(res)
        }
    }

    fun buildBulkPreview(propertyId: String, yearMonth: String): BulkBillPreview {
        val s = uiState.value
        return BillingEngine.buildBulkBillPreview(
            propertyId = propertyId,
            yearMonth = yearMonth,
            units = s.units,
            tenants = s.tenants.associateBy { it.tenantId },
            tenancies = s.tenancies,
            readings = s.meterReadings,
            bills = s.bills,
            allocations = s.allocations
        )
    }

    fun buildPeriodBulkPreview(propertyId: String): BulkBillPreview {
        val s = uiState.value
        return BillingEngine.buildBulkBillPreviewForEligiblePeriods(
            propertyId = propertyId,
            units = s.units,
            tenants = s.tenants.associateBy { it.tenantId },
            tenancies = s.tenancies,
            readings = s.meterReadings,
            bills = s.bills,
            allocations = s.allocations
        )
    }

    fun generateBulkBills(
        propertyId: String,
        yearMonth: String,
        onDone: (BulkGenerationSummary) -> Unit
    ) {
        viewModelScope.launch {
            val summary = repository.generateBulkBills(landlordId, propertyId, yearMonth)
            onDone(summary)
        }
    }

    fun generateBulkBillsForEligiblePeriods(
        propertyId: String,
        onDone: (BulkGenerationSummary) -> Unit
    ) {
        viewModelScope.launch {
            val summary = repository.generateBulkBillsForEligiblePeriods(landlordId, propertyId)
            onDone(summary)
        }
    }

    fun correctUnpaidBill(
        billId: String,
        newRentPaise: Long,
        newElectricityPaise: Long,
        reason: String,
        onDone: (Result<BillEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.correctUnpaidBill(landlordId, billId, newRentPaise, newElectricityPaise, reason)
            onDone(res)
        }
    }

    fun recordReadingAndGenerateBill(
        propertyId: String,
        unitId: String,
        tenancyId: String,
        periodStart: String,
        periodEnd: String,
        previousReadingOverride: Long?,
        currentReading: Long,
        readingDate: String,
        rentAmountOverridePaise: Long? = null,
        photoUriString: String? = null,
        photoFileName: String? = null,
        photoMimeType: String? = null,
        photoFileSize: Long = 0L,
        onDone: (Result<Pair<MeterReadingEntity, BillEntity>>) -> Unit
    ) {
        viewModelScope.launch {
            var docId: String? = null
            if (!photoUriString.isNullOrBlank()) {
                val docRes = repository.saveDocument(
                    landlordId = landlordId,
                    documentType = "METER_PHOTO",
                    fileName = photoFileName ?: "meter_${periodStart}.jpg",
                    localUriOrPath = photoUriString,
                    mimeType = photoMimeType ?: "image/jpeg",
                    fileSize = maxOf(1L, photoFileSize),
                    propertyId = propertyId,
                    unitId = unitId,
                    tenancyId = tenancyId
                )
                docId = docRes.getOrNull()?.documentId
            }
            val currentState = uiState.value
            val resolvedPreviousReading = previousReadingOverride ?: run {
                val latestReading = currentState.meterReadings
                    .filter { it.tenancyId == tenancyId }
                    .maxWithOrNull(compareBy<MeterReadingEntity> { it.readingDate }.thenBy { it.createdAt })
                val tenancy = currentState.tenancies.firstOrNull { it.tenancyId == tenancyId }
                latestReading?.currentReading ?: tenancy?.initialMeterReading ?: 0L
            }
            val res = repository.recordReadingAndGenerateBill(
                landlordId = landlordId,
                propertyId = propertyId,
                unitId = unitId,
                tenancyId = tenancyId,
                periodStart = periodStart,
                periodEnd = periodEnd,
                previousReading = resolvedPreviousReading,
                currentReading = currentReading,
                readingDate = readingDate,
                rentAmountOverridePaise = rentAmountOverridePaise,
                photoDocumentId = docId
            )
            onDone(res)
        }
    }

    fun generateSeparateMonthlyBillsWithReadings(
        propertyId: String,
        unitId: String,
        tenancyId: String,
        entries: List<MonthlySplitReadingEntry>,
        onDone: (Result<List<BillEntity>>) -> Unit
    ) {
        viewModelScope.launch {
            onDone(
                repository.generateSeparateMonthlyBillsWithReadings(
                    landlordId = landlordId,
                    propertyId = propertyId,
                    unitId = unitId,
                    tenancyId = tenancyId,
                    entries = entries
                )
            )
        }
    }

    fun checkBillDeletion(billId: String, onResult: (BillDeleteCheckResult) -> Unit) {
        viewModelScope.launch {
            onResult(repository.checkBillDeletion(landlordId, billId))
        }
    }

    fun getBillDeleteImpact(billId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getBillDeleteImpact(landlordId, billId))
        }
    }

    fun deleteBillCascade(
        billId: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.deleteBillCascade(landlordId, billId)
            onDone(res)
        }
    }

    fun deleteUnpaidBill(
        billId: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.deleteBillCascade(landlordId, billId)
            onDone(res)
        }
    }

    data class StagedAttachment(
        val uriString: String,
        val fileName: String,
        val mimeType: String,
        val fileSize: Long
    )

    fun recordPayment(
        billId: String,
        amountPaise: Long,
        paymentMethod: String,
        paymentDate: String,
        transactionReference: String?,
        notes: String?,
        onDone: (Result<Pair<PaymentEntity, ReceiptEntity>>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.recordPayment(
                landlordId, billId, amountPaise, paymentMethod, paymentDate, transactionReference, notes
            )
            onDone(res)
        }
    }

    fun recordPaymentWithAttachments(
        billId: String,
        amountPaise: Long,
        paymentMethod: String,
        paymentDate: String,
        transactionReference: String?,
        notes: String?,
        attachments: List<StagedAttachment>,
        onDone: (Result<Pair<PaymentEntity, ReceiptEntity>>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.recordPayment(
                landlordId = landlordId,
                billId = billId,
                amountPaise = amountPaise,
                paymentMethod = paymentMethod,
                paymentDate = paymentDate,
                transactionReference = transactionReference,
                notes = notes
            )
            res.onSuccess { (payment, _) ->
                val propertyId = uiState.value.units.firstOrNull { it.unitId == payment.unitId }?.propertyId
                    ?: uiState.value.bills.firstOrNull { it.billId == payment.billId }?.propertyId
                for (att in attachments) {
                    repository.saveDocument(
                        landlordId = landlordId,
                        documentType = "PAYMENT_PROOF",
                        fileName = att.fileName,
                        localUriOrPath = att.uriString,
                        mimeType = att.mimeType,
                        fileSize = maxOf(1L, att.fileSize),
                        propertyId = propertyId,
                        unitId = payment.unitId,
                        tenantId = payment.tenantId,
                        billId = payment.billId,
                        paymentId = payment.paymentId
                    )
                }
            }
            onDone(res)
        }
    }

    fun updatePaymentDetails(
        paymentId: String,
        paymentDate: String,
        paymentMethod: String,
        notes: String?,
        onDone: (Result<PaymentEntity>) -> Unit
    ) {
        viewModelScope.launch {
            onDone(repository.updatePaymentDetails(landlordId, paymentId, paymentDate, paymentMethod, notes))
        }
    }

    fun reversePayment(paymentId: String, reason: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.reversePayment(landlordId, paymentId, reason)
            onDone(res)
        }
    }

    fun getPaymentDeleteImpact(paymentId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getPaymentDeleteImpact(landlordId, paymentId))
        }
    }

    fun deletePaymentCascade(paymentId: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.deletePaymentCascade(landlordId, paymentId)
            onDone(res)
        }
    }

    fun getReadingDeleteImpact(readingId: String, onResult: (EntityDeleteImpact) -> Unit) {
        viewModelScope.launch {
            onResult(repository.getReadingDeleteImpact(landlordId, readingId))
        }
    }

    fun saveDocument(
        documentType: String,
        fileName: String,
        uriString: String,
        mimeType: String,
        fileSize: Long,
        tenantId: String? = null,
        tenancyId: String? = null,
        paymentId: String? = null,
        propertyId: String? = null,
        unitId: String? = null,
        onDone: (Result<DocumentEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.saveDocument(
                landlordId = landlordId,
                documentType = documentType,
                fileName = fileName,
                localUriOrPath = uriString,
                mimeType = mimeType,
                fileSize = fileSize,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                tenancyId = tenancyId,
                paymentId = paymentId
            )
            onDone(res)
        }
    }

    fun deleteDocument(documentId: String) {
        viewModelScope.launch { repository.deleteDocument(landlordId, documentId) }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(landlordId, id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            val markedCount = repository.markAllNotificationsRead(landlordId)
            if (markedCount > 0) {
                showMessage("All notifications marked as read.")
            }
        }
    }

    fun updateProfile(
        fullName: String,
        phone: String?,
        profilePhotoPath: String? = null,
        clearProfilePhoto: Boolean = false,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.updateLandlordProfile(
                landlordId = landlordId,
                fullName = fullName,
                phone = phone,
                profilePhotoPath = profilePhotoPath,
                clearProfilePhoto = clearProfilePhoto
            )
            onDone(res)
        }
    }

    fun updateOwnerPaymentSettings(
        ownerName: String?,
        upiId: String?,
        paymentInstructions: String?,
        newQrSourceUriOrPath: String? = null,
        removeQrImage: Boolean = false,
        onDone: (Result<LandlordEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.updateOwnerPaymentSettings(
                    landlordId = landlordId,
                    ownerName = ownerName,
                    upiId = upiId,
                    paymentInstructions = paymentInstructions,
                    newQrSourceUriOrPath = newQrSourceUriOrPath,
                    removeQrImage = removeQrImage
                )
            }
            onDone(res)
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            securityManager.setLanguageCode(code)
            val l = uiState.value.landlord
            if (l != null) {
                repository.updateLandlordProfile(landlordId, l.fullName, l.phone, languageCode = code)
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            securityManager.setThemeMode(mode)
        }
    }

    fun applyThemeAppearance(
        mode: ThemeMode,
        primaryArgb: Long,
        secondaryArgb: Long,
        presetId: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            securityManager.saveThemeAppearance(
                mode = mode,
                primaryArgb = primaryArgb,
                secondaryArgb = secondaryArgb,
                presetId = presetId
            )
            onDone()
        }
    }

    fun resetThemeAppearance(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            securityManager.saveThemeAppearance(
                mode = ThemeMode.LIGHT,
                primaryArgb = ThemeDefaults.DEFAULT_PRIMARY_ARGB,
                secondaryArgb = ThemeDefaults.DEFAULT_SECONDARY_ARGB,
                presetId = ThemeDefaults.DEFAULT_PRESET_ID
            )
            onDone()
        }
    }

    fun revokeDevice(deviceId: String, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.revokeDevice(landlordId, deviceId)
            res.onSuccess {
                // Attempt immediate cloud sync so the revoked device loses access promptly when online.
                runCatching { repository.syncNow(landlordId) }
                showMessage("Device removed. Its future cloud synchronization access has been revoked.")
            }.onFailure { err ->
                showMessage(err.message ?: "Unable to remove device.")
            }
            onDone(res)
        }
    }

    fun verifyPin(pin: String, onResult: (PinSecurityManager.PinVerifyResult) -> Unit) {
        viewModelScope.launch {
            onResult(securityManager.verifyPin(pin))
        }
    }

    fun clearAllBusinessData(onDone: (Result<ClearDataResult>) -> Unit) {
        viewModelScope.launch {
            val res = repository.clearAllBusinessData(landlordId)
            onDone(res)
        }
    }

    fun clearBackupReports() {
        _backupProgress.value = BackupOperationProgress()
        _latestBackupReport.value = null
        _latestRestoreReport.value = null
    }

    fun createCompleteZipBackup(onDone: (Result<CompleteBackupReport>) -> Unit) {
        viewModelScope.launch {
            _backupProgress.value = BackupOperationProgress(
                phase = BackupProgressPhase.EXPORTING_DATABASE,
                completedItems = 0,
                totalItems = 1,
                message = "Preparing complete ZIP backup…"
            )
            val res = withContext(Dispatchers.IO) {
                repository.createCompleteZipBackup(landlordId, recordTimestamp = true) { progress ->
                    _backupProgress.value = progress
                }
            }
            res.onSuccess { report ->
                _latestBackupReport.value = report
            }.onFailure { err ->
                _backupProgress.value = BackupOperationProgress(
                    phase = BackupProgressPhase.FAILED,
                    message = err.message ?: "Backup creation failed."
                )
            }
            onDone(res)
        }
    }

    fun shareBackupZip(zipFile: File) {
        pdfService.shareFile(
            file = zipFile,
            mimeType = "application/zip",
            title = "RentBillBook Complete Backup (${zipFile.name})"
        )
    }

    fun saveBackupZipToUri(zipFile: File, targetUri: Uri, onDone: (Result<Long>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                repository.backupZipManager.copyZipToOutputUri(zipFile, targetUri)
            }
            onDone(res)
        }
    }

    fun inspectBackupFile(
        uri: Uri,
        displayName: String,
        onDone: (Result<UnifiedBackupInspectionSummary>) -> Unit
    ) {
        viewModelScope.launch {
            _backupProgress.value = BackupOperationProgress(
                phase = BackupProgressPhase.INSPECTING_ARCHIVE,
                completedItems = 0,
                totalItems = 1,
                message = "Validating backup archive…"
            )
            val res = withContext(Dispatchers.IO) {
                repository.inspectAnyBackup(landlordId, uri, displayName)
            }
            _backupProgress.value = BackupOperationProgress()
            onDone(res)
        }
    }

    fun restoreFromUnifiedBackup(
        inspection: UnifiedBackupInspectionSummary,
        mode: RestoreMode,
        confirmOverwrite: Boolean,
        onDone: (Result<CompleteRestoreReport>) -> Unit
    ) {
        viewModelScope.launch {
            _backupProgress.value = BackupOperationProgress(
                phase = BackupProgressPhase.INSPECTING_ARCHIVE,
                completedItems = 0,
                totalItems = 1,
                message = "Preparing restore…"
            )
            val res = withContext(Dispatchers.IO) {
                repository.restoreFromInspectedBackup(
                    landlordId = landlordId,
                    inspection = inspection,
                    mode = mode,
                    confirmOverwrite = confirmOverwrite
                ) { progress ->
                    _backupProgress.value = progress
                }
            }
            res.onSuccess { report ->
                _latestRestoreReport.value = report
            }.onFailure { err ->
                _backupProgress.value = BackupOperationProgress(
                    phase = BackupProgressPhase.FAILED,
                    message = err.message ?: "Restore failed."
                )
            }
            onDone(res)
        }
    }

    fun createAndShareBackup(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val json = repository.createJsonBackup(landlordId, recordTimestamp = false)
                val file = pdfService.writeJsonBackupFile(json)
                securityManager.recordLastBackup(System.currentTimeMillis())
                pdfService.shareFile(file, "application/json", "RentBillBook Backup (JSON)")
                onDone(Result.success(file.name))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    fun inspectBackupJson(jsonText: String): Result<BackupInspectionSummary> {
        return repository.inspectJsonBackup(landlordId, jsonText)
    }

    fun restoreFromBackupJson(jsonText: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = repository.restoreFromJsonBackup(landlordId, jsonText)
            onDone(res)
        }
    }

    fun exportExcel(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val s = uiState.value
                val file = pdfService.generateExcelExport(
                    bills = s.bills,
                    tenantsById = s.tenants.associateBy { it.tenantId },
                    unitsById = s.units.associateBy { it.unitId },
                    properties = s.properties,
                    tenancies = s.tenancies,
                    payments = s.payments,
                    deposits = s.deposits
                )
                pdfService.shareFile(
                    file,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "RentBillBook Excel Export"
                )
                onDone(Result.success(file.name))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    fun exportReportsPdf(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val report = monthlyFinancialSummary(DateUtils.currentYearMonth())
                val landlordName = uiState.value.landlord?.fullName ?: landlordDisplayName
                val file = pdfService.generateFinancialReportPdf(report, landlordName)
                pdfService.shareFile(
                    file = file,
                    mimeType = "application/pdf",
                    title = "RentBillBook Financial Report — ${report.periodOrSubjectLabel}"
                )
                onDone(Result.success(file.name))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    fun exportJsonAppData(onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val json = repository.createJsonBackup(landlordId, recordTimestamp = false)
                val file = pdfService.writeJsonBackupFile(json)
                pdfService.shareFile(file, "application/json", "RentBillBook App Data (JSON)")
                onDone(Result.success(file.name))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    fun shareBillPdf(bill: BillEntity, preferWhatsApp: Boolean = false) {
        viewModelScope.launch {
            val s = uiState.value
            val lineItems = repository.getLineItemsForBill(landlordId, bill.billId)
            val tenancy = s.tenancies.firstOrNull { it.tenancyId == bill.tenancyId }
            val unit = s.units.firstOrNull { it.unitId == (tenancy?.unitId ?: bill.unitId) }
                ?: s.units.firstOrNull { it.unitId == bill.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == bill.tenantId }
            val file = pdfService.generateBillPdf(
                landlord = s.landlord,
                property = property,
                unit = unit,
                tenant = tenant,
                bill = bill,
                lineItems = lineItems,
                allUnits = s.units,
                allProperties = s.properties,
                allBills = s.bills
            )
            pdfService.shareFile(file, "application/pdf", file.name, preferWhatsApp)
        }
    }

    fun shareBillDirectWhatsApp(
        context: Context,
        bill: BillEntity,
        onResult: (WhatsAppPdfShareResult, File, String, String?) -> Unit
    ) {
        viewModelScope.launch {
            val s = uiState.value
            val lineItems = repository.getLineItemsForBill(landlordId, bill.billId)
            val tenancy = s.tenancies.firstOrNull { it.tenancyId == bill.tenancyId }
            val unit = s.units.firstOrNull { it.unitId == (tenancy?.unitId ?: bill.unitId) }
                ?: s.units.firstOrNull { it.unitId == bill.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == bill.tenantId }
            val file = withContext(Dispatchers.IO) {
                pdfService.generateBillPdf(
                    landlord = s.landlord,
                    property = property,
                    unit = unit,
                    tenant = tenant,
                    bill = bill,
                    lineItems = lineItems,
                    allUnits = s.units,
                    allProperties = s.properties,
                    allBills = s.bills
                )
            }
            val message = TenantCommunicationHelper.buildBillShareMessage(
                billNumber = bill.billNumber,
                unitName = unit?.unitName ?: bill.unitId,
                propertyName = property?.propertyName,
                tenantName = tenant?.fullName,
                periodLabel = DateUtils.formatStoredBillPeriodLabel(bill.billingPeriodStart, bill.billingPeriodEnd),
                totalPayableText = MoneyFormatter.formatPaise(bill.totalPayablePaise),
                remainingText = MoneyFormatter.formatPaise(bill.remainingAmountPaise)
            )
            val result = TenantCommunicationHelper.sharePdfToTenantWhatsApp(
                context = context,
                pdfFile = file,
                rawMobileNumber = tenant?.mobileNumber,
                message = message
            )
            onResult(result, file, message, tenant?.tenantId)
        }
    }

    fun downloadBillPdf(bill: BillEntity) {
        viewModelScope.launch {
            val s = uiState.value
            val lineItems = repository.getLineItemsForBill(landlordId, bill.billId)
            val tenancy = s.tenancies.firstOrNull { it.tenancyId == bill.tenancyId }
            val unit = s.units.firstOrNull { it.unitId == (tenancy?.unitId ?: bill.unitId) }
                ?: s.units.firstOrNull { it.unitId == bill.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == bill.tenantId }
            val file = pdfService.generateBillPdf(
                landlord = s.landlord,
                property = property,
                unit = unit,
                tenant = tenant,
                bill = bill,
                lineItems = lineItems,
                allUnits = s.units,
                allProperties = s.properties,
                allBills = s.bills
            )
            pdfService.savePdfToDownloads(file)
                .onSuccess { savedName -> showMessage("Saved PDF: $savedName") }
                .onFailure { err -> showMessage("Failed to save PDF: ${err.message}") }
        }
    }

    fun shareReceiptPdf(payment: PaymentEntity, receipt: ReceiptEntity, preferWhatsApp: Boolean = false) {
        viewModelScope.launch {
            val s = uiState.value
            val bill = s.bills.firstOrNull { it.billId == payment.billId }
            val tenancy = bill?.let { b -> s.tenancies.firstOrNull { it.tenancyId == b.tenancyId } }
            val unit = s.units.firstOrNull { it.unitId == (bill?.unitId ?: tenancy?.unitId ?: payment.unitId) }
                ?: s.units.firstOrNull { it.unitId == payment.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill?.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill?.tenantId ?: payment.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == payment.tenantId }
            val file = pdfService.generateReceiptPdf(
                landlord = s.landlord,
                property = property,
                unit = unit,
                tenant = tenant,
                bill = bill,
                payment = payment,
                receipt = receipt,
                allPayments = s.payments,
                allBills = s.bills,
                allUnits = s.units,
                allProperties = s.properties,
                autoSyncEnabled = s.securityPrefs.autoSyncEnabled
            )
            repository.updateReceiptPdfPath(landlordId, receipt.receiptId, file.name)
            pdfService.shareFile(file, "application/pdf", file.name, preferWhatsApp)
        }
    }

    fun sharePaymentDirectWhatsApp(
        context: Context,
        payment: PaymentEntity,
        receipt: ReceiptEntity,
        onResult: (WhatsAppPdfShareResult, File, String, String?) -> Unit
    ) {
        viewModelScope.launch {
            val s = uiState.value
            val bill = s.bills.firstOrNull { it.billId == payment.billId }
            val tenancy = bill?.let { b -> s.tenancies.firstOrNull { it.tenancyId == b.tenancyId } }
            val unit = s.units.firstOrNull { it.unitId == (bill?.unitId ?: tenancy?.unitId ?: payment.unitId) }
                ?: s.units.firstOrNull { it.unitId == payment.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill?.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill?.tenantId ?: payment.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == payment.tenantId }
            val file = withContext(Dispatchers.IO) {
                pdfService.generateReceiptPdf(
                    landlord = s.landlord,
                    property = property,
                    unit = unit,
                    tenant = tenant,
                    bill = bill,
                    payment = payment,
                    receipt = receipt,
                    allPayments = s.payments,
                    allBills = s.bills,
                    allUnits = s.units,
                    allProperties = s.properties,
                    autoSyncEnabled = s.securityPrefs.autoSyncEnabled
                )
            }
            repository.updateReceiptPdfPath(landlordId, receipt.receiptId, file.name)
            val message = TenantCommunicationHelper.buildReceiptShareMessage(
                receiptNumber = receipt.receiptNumber,
                unitName = unit?.unitName ?: payment.unitId,
                propertyName = property?.propertyName,
                tenantName = tenant?.fullName,
                amountText = MoneyFormatter.formatPaise(payment.amountPaise),
                paymentDateText = DateUtils.formatDisplayDate(payment.paymentDate),
                paymentMethod = payment.paymentMethod,
                periodLabel = bill?.takeIf {
                    it.billingPeriodStart.isNotBlank() && it.billingPeriodEnd.isNotBlank()
                }?.let { DateUtils.formatStoredBillPeriodLabel(it.billingPeriodStart, it.billingPeriodEnd) }
            )
            val result = TenantCommunicationHelper.sharePdfToTenantWhatsApp(
                context = context,
                pdfFile = file,
                rawMobileNumber = tenant?.mobileNumber,
                message = message
            )
            onResult(result, file, message, tenant?.tenantId)
        }
    }

    fun downloadReceiptPdf(payment: PaymentEntity, receipt: ReceiptEntity) {
        viewModelScope.launch {
            val s = uiState.value
            val bill = s.bills.firstOrNull { it.billId == payment.billId }
            val tenancy = bill?.let { b -> s.tenancies.firstOrNull { it.tenancyId == b.tenancyId } }
            val unit = s.units.firstOrNull { it.unitId == (bill?.unitId ?: tenancy?.unitId ?: payment.unitId) }
                ?: s.units.firstOrNull { it.unitId == payment.unitId }
            val property = s.properties.firstOrNull { it.propertyId == (unit?.propertyId ?: bill?.propertyId) }
            val tenant = s.tenants.firstOrNull { it.tenantId == (tenancy?.tenantId ?: bill?.tenantId ?: payment.tenantId) }
                ?: s.tenants.firstOrNull { it.tenantId == payment.tenantId }
            val file = pdfService.generateReceiptPdf(
                landlord = s.landlord,
                property = property,
                unit = unit,
                tenant = tenant,
                bill = bill,
                payment = payment,
                receipt = receipt,
                allPayments = s.payments,
                allBills = s.bills,
                allUnits = s.units,
                allProperties = s.properties,
                autoSyncEnabled = s.securityPrefs.autoSyncEnabled
            )
            repository.updateReceiptPdfPath(landlordId, receipt.receiptId, file.name)
            pdfService.savePdfToDownloads(file)
                .onSuccess { savedName -> showMessage("Saved receipt PDF: $savedName") }
                .onFailure { err -> showMessage("Failed to save receipt PDF: ${err.message}") }
        }
    }

    suspend fun getReminderById(reminderId: String): TenancyReminderEntity? =
        repository.getReminders(landlordId).firstOrNull { it.reminderId == reminderId }

    fun shareMonthlyReportPdf(yearMonth: String) {
        viewModelScope.launch {
            val report = monthlyReport(yearMonth)
            val file = pdfService.generateMonthlyReportPdf(report, uiState.value.landlord?.fullName ?: "Landlord")
            pdfService.shareFile(file, "application/pdf", "Monthly Collection Report $yearMonth")
        }
    }

    fun shareYearlyReportPdf(year: Int) {
        viewModelScope.launch {
            val report = yearlyReport(year)
            val file = pdfService.generateYearlyReportPdf(report, uiState.value.landlord?.fullName ?: "Landlord")
            pdfService.shareFile(file, "application/pdf", "Yearly Collection Report $year")
        }
    }

    fun monthlyReport(yearMonth: String): MonthlyCollectionReport {
        val s = uiState.value
        return BillingEngine.buildMonthlyReport(yearMonth, s.units, s.bills, s.payments, s.allocations)
    }

    fun yearlyReport(year: Int): YearlyCollectionReport {
        val s = uiState.value
        return BillingEngine.buildYearlyReport(year, s.units, s.bills, s.payments, s.allocations)
    }

    fun monthlyFinancialSummary(yearMonth: String): FinancialReportSummary {
        val s = uiState.value
        return BillingEngine.buildMonthlyFinancialSummary(yearMonth, s.bills, s.payments, s.allocations)
    }

    fun yearlyFinancialSummary(year: Int): FinancialReportSummary {
        val s = uiState.value
        return BillingEngine.buildYearlyFinancialSummary(year, s.bills, s.payments, s.allocations)
    }

    fun tenantFinancialSummary(tenantId: String?): FinancialReportSummary {
        val s = uiState.value
        val tenant = tenantId?.let { id -> s.tenants.firstOrNull { it.tenantId == id } }
        val activeTcys = tenant?.let { t ->
            s.tenancies.filter { it.tenantId == t.tenantId && it.tenancyStatus == "ACTIVE" }
        }.orEmpty()
        val unitLabel = activeTcys
            .mapNotNull { tcy -> s.units.firstOrNull { it.unitId == tcy.unitId }?.unitName }
            .distinct()
            .joinToString(", ")
            .ifBlank { null }
        return BillingEngine.buildTenantFinancialSummary(tenant, unitLabel, s.bills, s.payments, s.allocations)
    }

    fun unitFinancialSummary(unitId: String?, yearMonth: String? = null, year: Int? = null): FinancialReportSummary {
        val s = uiState.value
        val unit = unitId?.let { id -> s.units.firstOrNull { it.unitId == id } }
        val property = unit?.let { u -> s.properties.firstOrNull { it.propertyId == u.propertyId } }
        return BillingEngine.buildUnitFinancialSummary(unit, property, s.bills, s.payments, s.allocations, yearMonth, year)
    }

    fun propertyFinancialSummary(propertyId: String?, yearMonth: String? = null, year: Int? = null): FinancialReportSummary {
        val s = uiState.value
        val property = propertyId?.let { id -> s.properties.firstOrNull { it.propertyId == id } }
        return BillingEngine.buildPropertyFinancialSummary(property, s.bills, s.payments, s.allocations, s.units, yearMonth, year)
    }

    fun exportFinancialReportPdf(
        report: FinancialReportSummary,
        saveToDownloads: Boolean,
        preferWhatsApp: Boolean = false,
        onComplete: ((Result<String>) -> Unit)? = null
    ) {
        viewModelScope.launch {
            try {
                val landlordName = uiState.value.landlord?.fullName ?: landlordDisplayName
                val file = pdfService.generateFinancialReportPdf(report, landlordName)
                if (saveToDownloads) {
                    val res = pdfService.savePdfToDownloads(file)
                    res.onSuccess { savedName -> showMessage("Saved $savedName to Downloads") }
                        .onFailure { err -> showMessage("Failed to save report PDF: ${err.message}") }
                    onComplete?.invoke(res)
                } else {
                    pdfService.shareFile(
                        file = file,
                        mimeType = "application/pdf",
                        title = "${report.reportType.label} Report — ${report.periodOrSubjectLabel}",
                        preferWhatsApp = preferWhatsApp
                    )
                    onComplete?.invoke(Result.success(file.name))
                }
            } catch (e: Exception) {
                showMessage("Failed to export report PDF: ${e.message}")
                onComplete?.invoke(Result.failure(e))
            }
        }
    }

    fun tenantWiseReport(): List<TenantReportRow> {
        val s = uiState.value
        val unitsById = s.units.associateBy { it.unitId }
        return s.tenants.map { t ->
            val activeTcys = s.tenancies.filter { it.tenantId == t.tenantId && it.tenancyStatus == "ACTIVE" }
            val activeUnitNames = activeTcys
                .mapNotNull { unitsById[it.unitId]?.unitName }
                .distinct()
                .joinToString(", ")
                .ifBlank { "Moved Out / Unassigned" }
            val tBills = s.bills.filter { it.tenantId == t.tenantId }
            val tPayments = s.payments.filter { it.tenantId == t.tenantId && (it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING") }
            TenantReportRow(
                tenantId = t.tenantId,
                tenantName = t.fullName,
                unitLabel = activeUnitNames,
                collectedPaise = tPayments.sumOf { it.amountPaise },
                outstandingPaise = BillingEngine.computeTenantOutstandingPaise(tBills, s.allocations),
                paymentCount = tPayments.size
            )
        }
    }

    fun unitWiseReport(): List<UnitReportRow> {
        val s = uiState.value
        val propsById = s.properties.associateBy { it.propertyId }
        return s.units.map { u ->
            val uBills = s.bills.filter { it.unitId == u.unitId }
            val uPayments = s.payments.filter { it.unitId == u.unitId && (it.paymentStatus == "ACCEPTED" || it.paymentStatus == "PENDING") }
            UnitReportRow(
                unitId = u.unitId,
                unitName = u.unitName,
                propertyName = propsById[u.propertyId]?.propertyName ?: "",
                occupancyStatus = u.occupancyStatus,
                collectedPaise = uPayments.sumOf { it.amountPaise },
                outstandingPaise = BillingEngine.computeTenantOutstandingPaise(uBills, s.allocations)
            )
        }
    }

    suspend fun getLineItems(billId: String): List<BillLineItemEntity> =
        repository.getLineItemsForBill(landlordId, billId)

    private data class CorePart1(
        val landlord: LandlordEntity?,
        val devices: List<UserDeviceEntity>,
        val properties: List<PropertyEntity>,
        val units: List<UnitEntity>,
        val tenants: List<TenantEntity>
    )

    private data class CorePart2(
        val tenancies: List<TenancyEntity>,
        val deposits: List<DepositEntity>,
        val rates: List<RateHistoryEntity>,
        val readings: List<MeterReadingEntity>,
        val bills: List<BillEntity>
    )

    private data class CorePart3(
        val payments: List<PaymentEntity>,
        val allocations: List<PaymentAllocationEntity>,
        val receipts: List<ReceiptEntity>,
        val docs: List<DocumentEntity>,
        val notifications: List<NotificationEntity>
    )

    private data class CorePart4(
        val audits: List<AuditLogEntity>,
        val queue: List<SyncQueueEntity>,
        val prefs: SecurityPreferences,
        val syncing: Boolean,
        val revoked: Boolean
    )

    class Factory(
        private val landlordId: String,
        private val displayName: String,
        private val email: String,
        private val repository: RentBillBookRepository,
        private val securityManager: PinSecurityManager,
        private val pdfService: PdfExportService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RentBillBookViewModel(landlordId, displayName, email, repository, securityManager, pdfService) as T
        }
    }
}
