package com.gopalcsccenter.app

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Shared billing and customer application records.
 * Customer submissions are stored separately from Admin-issued billing records.
 */
object BillingRepository {
    private const val ADMIN_EMAIL = "636657750019@gopalcsccenter.app"
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private fun isAdmin(): Boolean = auth.currentUser?.email == ADMIN_EMAIL

    private fun isCustomer(): Boolean =
        auth.currentUser?.email?.matches(Regex("customer-[0-9]{10}@gopalcsccenter\\.app")) == true

    fun saveBill(
        bill: Map<String, Any>,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            onComplete(false, "अर्ज Cloud मध्ये पाठवण्यासाठी ग्राहक लॉगिन आवश्यक आहे.")
            return
        }
        val billNumber = bill["billNumber"]?.toString()?.trim().orEmpty()
        if (billNumber.isBlank()) {
            onComplete(false, "अर्ज क्रमांक उपलब्ध नाही")
            return
        }

        val collection = when {
            isAdmin() -> "billingRecords"
            isCustomer() -> "applications"
            else -> {
                onComplete(false, "या खात्याला अर्ज Cloud मध्ये सेव्ह करण्याची परवानगी नाही.")
                return
            }
        }
        val cloudRecord = HashMap(bill)
        cloudRecord["createdBy"] = user.uid
        cloudRecord["submittedByEmail"] = user.email ?: ""

        db.collection(collection).document(billNumber)
            .set(cloudRecord)
            .addOnSuccessListener { onComplete(true, null) }
            .addOnFailureListener { error ->
                onComplete(false, error.localizedMessage ?: "Cloud मध्ये अर्ज सेव्ह झाला नाही")
            }
    }

    fun updateApplicationStatus(
        billNumber: String,
        status: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        if (!isAdmin()) {
            onComplete(false, "फक्त Admin अर्जाची स्थिती बदलू शकतो.")
            return
        }
        val id = billNumber.trim()
        if (id.isBlank()) {
            onComplete(false, "अर्ज क्रमांक उपलब्ध नाही")
            return
        }
        val applicationsRef = db.collection("applications").document(id)
        applicationsRef.get()
            .addOnSuccessListener { application ->
                val target = if (application.exists()) applicationsRef
                    else db.collection("billingRecords").document(id)
                target.update("applicationStatus", status)
                    .addOnSuccessListener { onComplete(true, null) }
                    .addOnFailureListener { error ->
                        onComplete(false, error.localizedMessage ?: "Cloud स्थिती अपडेट झाली नाही")
                    }
            }
            .addOnFailureListener { error ->
                onComplete(false, error.localizedMessage ?: "Cloud अर्ज तपासता आला नाही")
            }
    }

    fun deleteBill(
        billNumber: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        if (!isAdmin()) {
            onComplete(false, "फक्त Admin अर्ज डिलीट करू शकतो.")
            return
        }
        val id = billNumber.trim()
        if (id.isBlank()) {
            onComplete(false, "अर्ज क्रमांक उपलब्ध नाही")
            return
        }
        val batch = db.batch()
        batch.delete(db.collection("billingRecords").document(id))
        batch.delete(db.collection("applications").document(id))
        batch.commit()
            .addOnSuccessListener { onComplete(true, null) }
            .addOnFailureListener { error ->
                onComplete(false, error.localizedMessage ?: "Cloud मधून अर्ज डिलीट झाला नाही")
            }
    }

    fun listenToApplications(
        onChanged: (List<Map<String, Any>>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration? {
        if (!isAdmin()) {
            onError("फक्त Admin Cloud अर्ज पाहू शकतो.")
            return null
        }
        return db.collection("applications")
            .orderBy("createdAt")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "Cloud अर्ज मिळाले नाहीत")
                } else {
                    onChanged(snapshot?.documents?.mapNotNull { document ->
                        document.data?.toMutableMap()?.apply {
                            put("billNumber", document.id)
                        }
                    } ?: emptyList())
                }
            }
    }

    fun listenToBills(
        onChanged: (List<Map<String, Any>>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration? {
        if (!isAdmin()) {
            onError("फक्त Admin बिल रेकॉर्ड पाहू शकतो.")
            return null
        }
        return db.collection("billingRecords")
            .orderBy("createdAt")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onError(error.localizedMessage ?: "बिल डेटा मिळाला नाही")
                } else {
                    onChanged(snapshot?.documents?.mapNotNull { it.data } ?: emptyList())
                }
            }
    }
}
