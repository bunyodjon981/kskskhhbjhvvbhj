package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SessionStorage
import com.example.data.model.IgSession
import com.example.data.model.ServicePackage
import com.example.data.model.ServiceType
import com.example.data.remote.FirebaseSyncService
import com.example.data.remote.InstagramApiClient
import com.example.data.repository.InstagramRepository
import com.example.ui.viewmodel.ServicesOrderController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ProfilAnaliz", appName)
    }

    @Test
    fun `parseServicesMap parses active packages from Firebase JSON`() {
        val root = JSONObject(
            """
            {
              "like_5": {"id": "like_5", "serviceType": "VIDEO_LIKE", "quantity": 5, "priceSom": 1000, "active": true},
              "like_20": {"id": "like_20", "serviceType": "VIDEO_LIKE", "quantity": 20, "priceSom": 3500, "active": true},
              "hidden_1": {"id": "hidden_1", "serviceType": "FOLLOWERS", "quantity": 50, "priceSom": 9000, "active": false}
            }
            """.trimIndent()
        )
        val parsed = FirebaseSyncService.parseServicesMap(root)
        assertEquals(2, parsed.size)
        assertEquals(ServiceType.VIDEO_LIKE, parsed[0].serviceType)
        assertEquals(5, parsed[0].quantity)
        assertEquals(1000L, parsed[0].priceSom)
        assertEquals(20, parsed[1].quantity)
        assertEquals(3500L, parsed[1].priceSom)
    }

    @Test
    fun `services order state stays isolated across account switches`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = InstagramRepository(
            api = InstagramApiClient(null),
            sessionStorage = SessionStorage(context),
            dao = db.appDao(),
        )
        var currentSession = IgSession("user_1", "first_user", "sid1", "csrf1", "")
        val controller = ServicesOrderController(
            repository = repo,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            getCurrentSession = { currentSession },
            getBalanceForUser = { 50_000L },
            updateBalanceForUser = { _, _ -> },
        )

        controller.onActiveAccountChanged("user_1")
        controller.openService(ServiceType.COMMENTS)
        controller.selectPackage(ServicePackage("comment_5", ServiceType.COMMENTS, 5, 1000L))
        assertEquals(ServiceType.COMMENTS, controller.state.value.selectedServiceType)
        assertEquals("comment_5", controller.state.value.selectedPackage?.id)

        currentSession = IgSession("user_2", "second_user", "sid2", "csrf2", "")
        controller.onActiveAccountChanged("user_2")
        assertNull(controller.state.value.selectedServiceType)
        assertNull(controller.state.value.selectedPackage)

        currentSession = IgSession("user_1", "first_user", "sid1", "csrf1", "")
        controller.onActiveAccountChanged("user_1")
        assertEquals(ServiceType.COMMENTS, controller.state.value.selectedServiceType)
        assertEquals("comment_5", controller.state.value.selectedPackage?.id)

        db.close()
    }
}
