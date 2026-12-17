package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.SaleItemDraft
import com.example.data.repository.SalesRepository
import com.example.data.repository.calculateEffectiveSalary
import com.example.ui.viewmodel.SalesViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalesRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: SalesRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SalesRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `initial seeding creates session with default shift, transfer, empty catalog, and denominations`() = runTest {
        repository.ensureInitialized()

        val session = repository.currentSession.first()
        assertNotNull(session)
        assertEquals("DÍA", session?.shift)

        val catalog = repository.catalog.first()
        assertEquals(0, catalog.size)

        val denoms = repository.currentDenominations.first()
        assertEquals(8, denoms.size)
        assertEquals(1000.0, denoms.first().value, 0.01)

        val transfers = repository.currentTransfers.first()
        assertEquals(1, transfers.size)
    }

    @Test
    fun `multiple transfers, admin rebate, extra deductions, product initial qty, and backup roundtrip work`() = runTest {
        repository.ensureInitialized()
        val initialSession = repository.currentSession.first()!!

        // Update shift to NOCHE
        repository.updateSessionShift(initialSession, "NOCHE")
        val nightSession = repository.currentSession.first()!!
        assertEquals("NOCHE", nightSession.shift)

        repository.commitSale(
            sessionId = nightSession.id,
            items = listOf(
                SaleItemDraft(name = "CERVEZA", qty = 5.0, price = 800.0),
                SaleItemDraft(name = "PANQUE", qty = 1.0, price = 250.0)
            )
        )

        // Set initial inventory for CERVEZA (24 - 5 = 19)
        repository.updateProductInitialQty(nightSession.id, "CERVEZA", 24.0)
        val states = repository.currentProductStates.first()
        assertEquals(24.0, states.first { it.productName == "CERVEZA" }.initialQty!!, 0.01)

        // Update denomination count
        val denoms = repository.currentDenominations.first()
        val thousandBill = denoms.first { it.value == 1000.0 }
        repository.updateDenomination(thousandBill.copy(count = 2))

        // Add second transfer and update both
        repository.addTransfer(nightSession.id)
        val transfers = repository.currentTransfers.first()
        assertEquals(2, transfers.size)
        repository.updateTransfer(transfers[0].copy(label = "Pago 1", baseAmount = 1500.0, pct = 10.0))
        repository.updateTransfer(transfers[1].copy(label = "Pago 2", baseAmount = 500.0, pct = 20.0))

        // Add extra deductions
        repository.addExtraDeduction(nightSession.id)
        val extras = repository.currentExtraDeductions.first()
        assertEquals(1, extras.size)
        repository.updateExtraDeduction(extras[0].copy(concept = "HIELO", amount = 200.0))

        // Update expenses including adminAmount & rebateAmount & salaryPct
        val updatedSession = repository.currentSession.first()!!
        repository.updateSessionExpenses(
            session = updatedSession,
            manualSales = 5000.0,
            salary = 500.0,
            salaryPct = 0.0,
            salaryPctMode = "SALES",
            usdAmount = 2.0,
            usdRate = 350.0,
            adminAmount = 300.0,
            adminNote = "Entrega admin",
            rebateAmount = 100.0,
            rebateNote = "Merma"
        )

        // Export & verify JSON
        val json = repository.exportBackupJson()
        assertTrue(json.contains("CERVEZA"))
        assertTrue(json.contains("Pago 2"))
        assertTrue(json.contains("HIELO"))
        assertTrue(json.contains("Entrega admin"))
        assertTrue(json.contains("NOCHE"))

        // Start a new session with shift DÍA
        // 5000 - (500 + 700 + (1500 + 500) + 300 + 100 + 200) = 1200
        repository.startNewSession(nextShift = "DÍA")
        assertEquals(0, repository.currentSales.first().size)
        assertEquals("DÍA", repository.currentSession.first()?.shift)

        val archived = repository.archivedSessions.first()
        assertEquals(1, archived.size)
        assertEquals("NOCHE", archived.first().shift)
        assertEquals(1200.0, archived.first().netExpectedSnapshot, 0.01)

        // Verify getSessionDetail preserves transfers, extra deductions, productStates & denominations
        val archivedDetail = repository.getSessionDetail(archived.first().id)
        assertNotNull(archivedDetail)
        assertEquals(2, archivedDetail!!.transfers.size)
        assertEquals(1, archivedDetail.extraDeductions.size)
        assertEquals("HIELO", archivedDetail.extraDeductions.first().concept)
        assertEquals(24.0, archivedDetail.productStates.first { it.productName == "CERVEZA" }.initialQty!!, 0.01)
        assertEquals(2, archivedDetail.denominations.first { it.value == 1000.0 }.count)

        val allDetails = repository.getAllSessionsDetails()
        assertEquals(2, allDetails.size)

        // Restore backup
        val restoreResult = repository.importBackupJson(json)
        assertTrue(restoreResult.isSuccess)
        assertEquals("NOCHE", repository.currentSession.first()?.shift)
        assertEquals(2, repository.currentTransfers.first().size)
        assertEquals(1, repository.currentExtraDeductions.first().size)
        assertEquals(24.0, repository.currentProductStates.first().first { it.productName == "CERVEZA" }.initialQty!!, 0.01)
        assertEquals(1, repository.currentSales.first().size)

        // Cancel restored sale
        val restoredSaleId = repository.currentSales.first().first().sale.id
        repository.cancelSale(restoredSaleId)
        assertEquals(0, repository.currentSales.first().size)
    }

    @Test
    fun `startNewSession uses sales sum when manualSales is zero`() = runTest {
        repository.ensureInitialized()
        val session = repository.currentSession.first()!!

        repository.commitSale(
            sessionId = session.id,
            items = listOf(SaleItemDraft(name = "CAFE", qty = 3.0, price = 150.0))
        )

        repository.startNewSession(nextShift = "NOCHE")
        val archived = repository.archivedSessions.first().first()
        assertEquals(450.0, archived.totalSalesSnapshot, 0.01)
        assertEquals(450.0, archived.netExpectedSnapshot, 0.01)
        assertEquals(1, archived.salesCountSnapshot)
        assertEquals("NOCHE", repository.currentSession.first()?.shift)
    }

    @Test
    fun `salary percentage modes, manual date, shift isolation, and backup roundtrip work`() = runTest {
        assertEquals(500.0, calculateEffectiveSalary(2000.0, 500.0, 0.0, "SALES"), 0.01)
        assertEquals(500.0, calculateEffectiveSalary(2000.0, 500.0, 0.0, "BASE"), 0.01)
        // Mode SALES: fixed base + % of sales
        assertEquals(700.0, calculateEffectiveSalary(2000.0, 500.0, 10.0, "SALES"), 0.01)
        assertEquals(4735.0, calculateEffectiveSalary(124500.0, 1000.0, 3.0, "SALES"), 0.01)
        // Mode BASE: guaranteed fixed base OR % of sales (whichever is higher, does not stack base)
        assertEquals(3735.0, calculateEffectiveSalary(124500.0, 1000.0, 3.0, "BASE"), 0.01)
        assertEquals(1500.0, calculateEffectiveSalary(50000.0, 1500.0, 3.0, "BASE"), 0.01)
        assertEquals(1500.0, calculateEffectiveSalary(30000.0, 1500.0, 3.0, "BASE"), 0.01)
        assertEquals(500.0, calculateEffectiveSalary(2000.0, 500.0, 10.0, "BASE"), 0.01)

        repository.ensureInitialized()
        val session = repository.currentSession.first()!!

        repository.updateSessionDate(session.id, "20/12/2026")
        repository.updateSessionShift(session, "NOCHE")
        repository.updateSessionExpenses(
            session = session,
            manualSales = 2000.0,
            salary = 500.0,
            salaryPct = 10.0,
            salaryPctMode = "SALES",
            usdAmount = 0.0,
            usdRate = 0.0
        )

        val updated = repository.currentSession.first()!!
        assertEquals("20/12/2026", updated.date)
        assertEquals("NOCHE", updated.shift)
        assertEquals(10.0, updated.salaryPct, 0.01)
        assertEquals("SALES", updated.salaryPctMode)

        val json = repository.exportBackupJson()
        assertTrue(json.contains("20/12/2026"))
        assertTrue(json.contains("\"salaryPct\": 10.0"))

        repository.startNewSession(nextShift = "DÍA")
        val archived = repository.archivedSessions.first().first()
        // 2000 - (500 + 200) = 1300
        assertEquals(1300.0, archived.netExpectedSnapshot, 0.01)

        assertTrue(repository.importBackupJson(json).isSuccess)
        val restored = repository.currentSession.first()!!
        assertEquals("20/12/2026", restored.date)
        assertEquals("NOCHE", restored.shift)
        assertEquals(10.0, restored.salaryPct, 0.01)
        assertEquals("SALES", restored.salaryPctMode)
    }

    @Test
    fun `cancelSaleItem updates total on multi-unit items and deletes sale when empty`() = runTest {
        repository.ensureInitialized()
        val session = repository.currentSession.first()!!

        repository.commitSale(
            sessionId = session.id,
            items = listOf(
                SaleItemDraft(name = "REFRESCO", qty = 3.0, price = 200.0),
                SaleItemDraft(name = "AGUA", qty = 1.0, price = 100.0)
            )
        )

        var sales = repository.currentSales.first()
        assertEquals(1, sales.size)
        assertEquals(700.0, sales.first().sale.total, 0.01)

        val refrescoItem = sales.first().items.first { it.name == "REFRESCO" }
        repository.cancelSaleItem(sales.first().sale.id, refrescoItem.id, qtyToRemove = 1.0)

        sales = repository.currentSales.first()
        assertEquals(1, sales.size)
        assertEquals(500.0, sales.first().sale.total, 0.01)
        assertEquals(2.0, sales.first().items.first { it.name == "REFRESCO" }.qty, 0.01)

        // Remove all remaining REFRESCO and AGUA
        val remainingRefresco = sales.first().items.first { it.name == "REFRESCO" }
        repository.cancelSaleItem(sales.first().sale.id, remainingRefresco.id, qtyToRemove = null)
        val aguaItem = repository.currentSales.first().first().items.first { it.name == "AGUA" }
        repository.cancelSaleItem(sales.first().sale.id, aguaItem.id, qtyToRemove = null)

        assertEquals(0, repository.currentSales.first().size)
    }

    @Test
    fun `catalog upsert rename and delete normalize names cleanly`() = runTest {
        repository.ensureInitialized()
        repository.upsertCatalogProduct(oldName = null, newName = "  cerveza   cristal ", price = 300.0)

        var catalog = repository.catalog.first()
        assertEquals(1, catalog.size)
        assertEquals("CERVEZA CRISTAL", catalog.first().name)
        assertEquals(300.0, catalog.first().price, 0.01)

        // Fix typo / rename
        repository.upsertCatalogProduct(oldName = "CERVEZA CRISTAL", newName = "CERVEZA BUCANERO", price = 350.0)
        catalog = repository.catalog.first()
        assertEquals(1, catalog.size)
        assertEquals("CERVEZA BUCANERO", catalog.first().name)
        assertEquals(350.0, catalog.first().price, 0.01)

        repository.deleteCatalogProduct("CERVEZA BUCANERO")
        assertEquals(0, repository.catalog.first().size)
    }

    @Test
    fun `closing report includes shift, manual date, salary pct, and product ini fin vend`() = runTest {
        repository.ensureInitialized()
        val session = repository.currentSession.first()!!
        repository.updateSessionDate(session.id, "21/12/2026")
        repository.updateSessionShift(session, "NOCHE")
        repository.commitSale(
            sessionId = session.id,
            items = listOf(SaleItemDraft(name = "MALTA", qty = 2.0, price = 250.0))
        )
        repository.updateProductInitialQty(session.id, "MALTA", 10.0)
        repository.updateSessionExpenses(
            session = session,
            manualSales = 500.0,
            salary = 100.0,
            salaryPct = 10.0,
            salaryPctMode = "SALES",
            usdAmount = 0.0,
            usdRate = 0.0
        )

        val detail = repository.getSessionDetail(session.id)!!
        val vm = SalesViewModel(ApplicationProvider.getApplicationContext<Application>())
        val report = vm.buildSingleSessionTextReport(detail)

        assertTrue(report.contains("21/12/2026"))
        assertTrue(report.contains("NOCHE"))
        assertTrue(report.contains("Salario: -$150.00"))
        assertTrue(report.contains("PRODUCTOS (Ini | Fin | Vend)"))
        assertTrue(report.contains("MALTA: Ini 10 | Fin 8 | Vend 2 ($500.00)"))
    }

    @Test
    fun `worker name persists across backup and reports localize to English`() = runTest {
        repository.ensureInitialized()
        val session = repository.currentSession.first()!!

        repository.updateSessionDate(session.id, "22/12/2026")
        repository.updateSessionShift(session, "NOCHE")
        repository.updateSessionWorker(session.id, "  Carlos   Perez  ")

        val updated = repository.currentSession.first()!!
        assertEquals("Carlos Perez", updated.workerName)

        val json = repository.exportBackupJson()
        assertTrue(json.contains("Carlos Perez"))

        repository.commitSale(
            sessionId = updated.id,
            items = listOf(SaleItemDraft(name = "MALTA", qty = 2.0, price = 250.0))
        )
        repository.updateProductInitialQty(updated.id, "MALTA", 10.0)
        repository.updateSessionExpenses(
            session = updated,
            manualSales = 500.0,
            salary = 100.0,
            salaryPct = 10.0,
            salaryPctMode = "SALES",
            usdAmount = 0.0,
            usdRate = 0.0
        )

        val app = ApplicationProvider.getApplicationContext<Application>()
        val detail = repository.getSessionDetail(updated.id)!!
        val vm = SalesViewModel(app)
        vm.setLanguage("en")
        assertEquals("en", app.getSharedPreferences("blackbox_prefs", Context.MODE_PRIVATE).getString("app_language", "es"))

        val enReport = vm.buildSingleSessionTextReport(detail)
        assertTrue(enReport.contains("NIGHT"))
        assertTrue(enReport.contains("Worker: Carlos Perez"))
        assertTrue(enReport.contains("Salary: -$150.00"))
        assertTrue(enReport.contains("PRODUCTS (Start | End | Sold)"))
        assertTrue(enReport.contains("MALTA: Start 10 | End 8 | Sold 2 ($500.00)"))

        vm.setLanguage("es")
        assertTrue(repository.importBackupJson(json).isSuccess)
        assertEquals("Carlos Perez", repository.currentSession.first()?.workerName)
    }

    @Test
    fun `deleteArchivedSession deletes archived shift and protects current session`() = runTest {
        repository.ensureInitialized()
        val firstSession = repository.currentSession.first()!!

        repository.commitSale(
            sessionId = firstSession.id,
            items = listOf(SaleItemDraft(name = "CAFE", qty = 2.0, price = 150.0))
        )
        repository.startNewSession(nextShift = "DÍA")

        val archivedBefore = repository.archivedSessions.first()
        assertEquals(1, archivedBefore.size)
        val archivedId = archivedBefore.first().id

        val activeId = repository.currentSession.first()!!.id
        // Active session must NOT be deleted
        assertEquals(false, repository.deleteArchivedSession(activeId))
        assertNotNull(repository.currentSession.first())

        // Archived session IS deleted cleanly along with its detail records
        assertEquals(true, repository.deleteArchivedSession(archivedId))
        assertEquals(0, repository.archivedSessions.first().size)
        assertEquals(null, repository.getSessionDetail(archivedId))
    }

    @Test
    fun `uiScale setting persists and clamps to safe bounds`() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SalesViewModel(app)
        vm.setUiScale(0.82f)
        assertEquals(0.82f, app.getSharedPreferences("blackbox_prefs", Context.MODE_PRIVATE).getFloat("ui_scale", 1.0f), 0.001f)

        vm.setUiScale(2.5f)
        assertEquals(1.3f, app.getSharedPreferences("blackbox_prefs", Context.MODE_PRIVATE).getFloat("ui_scale", 1.0f), 0.001f)

        vm.setUiScale(1.0f)
    }
}
