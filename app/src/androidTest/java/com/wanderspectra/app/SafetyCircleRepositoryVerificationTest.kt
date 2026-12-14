package com.wanderspectra.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * SCRUM-88: additive instrumentation verification of the current repository.
 * Requires internet, a signed-in caregiver, and an existing child profile.
 * Uses deployed security rules. Does not create accounts or change child data.
 * Creates only a uniquely named test member and cleans it up in finally.
 * Does not verify cross-account denial, legacy records, or notification delivery.
 * Parent deletion is verified through an authorized server query. Rules prevent
 * independently reading assignments after parent deletion; that check is manual.
 */
@RunWith(AndroidJUnit4::class)
class SafetyCircleRepositoryVerificationTest {
    private fun <T> callbackResult(
        action: ((T) -> Unit, (Exception) -> Unit) -> Unit
    ): T {
        val result = TaskCompletionSource<T>()
        action({ result.trySetResult(it) }, { result.trySetException(it) })
        return Tasks.await(result.task, 30, TimeUnit.SECONDS)
    }

    @Test
    fun authenticatedMemberRoundTripAndCleanup() {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw AssertionError("Sign in to WanderSpectra before running SCRUM-88.")
        val uid = user.uid
        val db = FirebaseFirestore.getInstance()
        val repository = SafetyCircleRepository(db)

        // Server reads prevent cached data from being mistaken for a cloud pass.
        val children = Tasks.await(
            db.collection("caregivers").document(uid).collection("children")
                .limit(1).get(Source.SERVER), 30, TimeUnit.SECONDS
        )
        assertFalse("Create a test child in the app before running SCRUM-88.", children.isEmpty)
        val childId = children.documents.first().id
        val testName = "SCRUM-88 temporary ${UUID.randomUUID()}"
        var createdMemberId: String? = null
        Log.i("SCRUM88", "Temporary member marker: $testName")

        val expected = SafetyCircleMember(
            caregiverId = uid,
            childId = childId,
            name = testName,
            relationship = "Test contact",
            phone = "202-555-0101",
            email = "scrum88@example.com",
            address = "SCRUM-88 test address",
            isActive = true,
            elopementAlertsEnabled = false,
            locationAccess = "DURING_ELOPEMENT"
        )
        var primaryFailure: Throwable? = null
        try {
            val saved = callbackResult<SafetyCircleMember> { success, failure ->
                repository.saveMemberWithAssignments(expected, setOf(childId), success, failure)
            }
            createdMemberId = saved.memberId
            assertTrue("Repository must generate a member ID.", saved.memberId.isNotBlank())
            val memberId = saved.memberId
            val ref = db.collection("safetyCircle").document(memberId)
            val expectedSaved = expected.copy(memberId = memberId)
            assertEquals(expectedSaved, saved)
            val snapshot = Tasks.await(ref.get(Source.SERVER), 30, TimeUnit.SECONDS)
            assertTrue("Member must exist on the server.", snapshot.exists())
            assertEquals(expectedSaved, snapshot.toObject(SafetyCircleMember::class.java))
            assertEquals(memberId, snapshot.getString("memberId"))
            assertEquals(uid, snapshot.getString("caregiverId"))
            assertEquals(childId, snapshot.getString("childId"))
            assertEquals(expected.name, snapshot.getString("name"))
            assertEquals(expected.relationship, snapshot.getString("relationship"))
            assertEquals(expected.phone, snapshot.getString("phone"))
            assertEquals(expected.email, snapshot.getString("email"))
            assertEquals(expected.address, snapshot.getString("address"))
            assertEquals(true, snapshot.getBoolean("active"))
            assertEquals(false, snapshot.getBoolean("elopementAlertsEnabled"))
            assertEquals(expected.locationAccess, snapshot.getString("locationAccess"))

            val members = callbackResult<List<SafetyCircleMember>> { success, failure ->
                repository.getMembersForCaregiver(uid, success, failure)
            }
            assertTrue(members.all { it.caregiverId == uid })
            assertEquals(expectedSaved, members.single { it.memberId == memberId })
            val assigned = callbackResult<Set<String>> { success, failure ->
                repository.getAssignedChildIds(memberId, success, failure)
            }
            assertEquals(setOf(childId), assigned)
            assertTrue(callbackResult<Boolean> { success, failure ->
                repository.isMemberAssignedToChild(expectedSaved, childId, success, failure)
            })
            assertFalse(callbackResult<Boolean> { success, failure ->
                repository.isMemberAssignedToChild(
                    expectedSaved, "scrum88_unassigned_${UUID.randomUUID()}", success, failure
                )
            })
            val serverAssignment = Tasks.await(
                ref.collection("assignedChildren").document(childId).get(Source.SERVER),
                30, TimeUnit.SECONDS
            )
            assertTrue(serverAssignment.exists())
            assertEquals(childId, serverAssignment.getString("childId"))
            assertNotNull(serverAssignment.getTimestamp("assignedAt"))
            Log.i("SCRUM88", "PASS: server round-trip, caregiver query, child association.")
        } catch (failure: Throwable) {
            primaryFailure = failure
            throw failure
        } finally {
            try {
                // Query only the authenticated caregiver, then match this run's UUID
                // marker. This also finds the test record if save acknowledgement timed out.
                val ownMembers = Tasks.await(
                    db.collection("safetyCircle").whereEqualTo("caregiverId", uid)
                        .get(Source.SERVER), 30, TimeUnit.SECONDS
                )
                val testDocuments = ownMembers.documents.filter {
                    it.getString("name") == testName &&
                        (createdMemberId == null || it.id == createdMemberId)
                }
                if (createdMemberId != null) {
                    assertEquals("Created test member must be found for cleanup.", 1, testDocuments.size)
                }
                testDocuments.forEach { document ->
                    callbackResult<Unit> { success, failure ->
                        repository.removeMember(document.id, { success(Unit) }, failure)
                    }
                }
                val remaining = Tasks.await(
                    db.collection("safetyCircle").whereEqualTo("caregiverId", uid)
                        .get(Source.SERVER), 30, TimeUnit.SECONDS
                )
                assertFalse("Temporary member remains on server.", remaining.documents.any {
                    it.getString("name") == testName
                })
                Log.i("SCRUM88", "PASS: temporary member absent from server caregiver query: $testName")
                Log.i("SCRUM88", "Assignment cleanup: removal callback succeeded; post-delete assignment read is restricted. Verify in console.")
                if (createdMemberId == null) {
                    Log.w("SCRUM88", "Save was not acknowledged. If network timed out, recheck this marker after reconnection: $testName")
                }
            } catch (cleanupFailure: Throwable) {
                Log.e("SCRUM88", "Cleanup unconfirmed; inspect only member marker $testName, id=$createdMemberId", cleanupFailure)
                val original = primaryFailure
                if (original != null) original.addSuppressed(cleanupFailure)
                else throw cleanupFailure
            }
        }
    }
}
