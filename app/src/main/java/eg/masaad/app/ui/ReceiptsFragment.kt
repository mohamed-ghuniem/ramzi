package eg.masaad.app.ui

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.data.Crypto
import eg.masaad.app.data.ReceiptEntity
import eg.masaad.app.ocr.ReceiptOcr
import eg.masaad.app.util.Arabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReceiptsFragment : Fragment() {

    private val app by lazy { requireActivity().application as MasaadApp }
    private val adapter = ReceiptAdapter()
    private var pendingUri: Uri? = null

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) pendingUri?.let { handleImage(it) }
    }
    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) handlePdf(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.fragment_receipts, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter

        view.findViewById<Button>(R.id.btn_capture).setOnClickListener { shoot() }
        view.findViewById<Button>(R.id.btn_pdf).setOnClickListener { openPdf.launch(arrayOf("application/pdf")) }

        val search = view.findViewById<EditText>(R.id.search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filter(s?.toString().orEmpty())
            }
        })

        viewLifecycleOwner.lifecycleScope.launch {
            app.db.receipts().all().collectLatest { items ->
                adapter.items = items
                adapter.notifyDataSetChanged()
                view.findViewById<TextView>(R.id.empty).visibility =
                    if (items.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun shoot() {
        val f = File(requireContext().cacheDir, "receipt.jpg")
        val uri = FileProvider.getUriForFile(requireContext(), requireContext().packageName + ".files", f)
        pendingUri = uri
        runCatching { takePicture.launch(uri) }.onFailure {
            Toast.makeText(requireContext(), "الكاميرا مش متاحة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleImage(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val raw = ReceiptOcr.textFromImage(requireContext(), uri)
            save(raw)
        }
    }

    private fun handlePdf(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            val raw = ReceiptOcr.textFromPdf(requireContext(), uri)
            save(raw)
        }
    }

    private suspend fun save(raw: String) {
        if (raw.isBlank()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(requireContext(), "مقدرتش أقرا حاجة من الملف ده", Toast.LENGTH_LONG).show()
            }
            return
        }
        val rec = ReceiptOcr.parse(raw)
        app.db.receipts().insert(rec)
        withContext(Dispatchers.Main) {
            Toast.makeText(
                requireContext(),
                "اتسجلت: " + rec.type + " — " + Arabic.egp(rec.amount),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun filter(q: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val norm = Arabic.normalize(q)
            val items = if (norm.isBlank()) {
                runCatching { app.db.receipts().all() }.let { null }
            } else null
            if (norm.isBlank()) {
                app.db.receipts().all().collectLatest { list ->
                    adapter.items = list
                    adapter.notifyDataSetChanged()
                }
            } else {
                adapter.items = runCatching { app.db.receipts().searchToken(Crypto.blindToken(norm)) }.getOrDefault(emptyList())
                adapter.notifyDataSetChanged()
            }
        }
    }

    private class ReceiptAdapter : RecyclerView.Adapter<ReceiptAdapter.VH>() {
        var items: List<ReceiptEntity> = emptyList()

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val line1: TextView = v.findViewById(R.id.line1)
            val line2: TextView = v.findViewById(R.id.line2)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_receipt, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val r = items[position]
            holder.line1.text = r.type + " — " + Arabic.egp(r.amount)
            val d = SimpleDateFormat("d/M/yyyy", Locale("ar")).format(Date(r.dateMillis))
            holder.line2.text = (if (r.entity.v.isBlank()) "" else r.entity.v + " · ") + Arabic.digits(d)
        }
    }
}
