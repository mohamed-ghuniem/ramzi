package eg.masaad.app.ui

import android.app.TimePickerDialog
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.data.ReminderEntity
import eg.masaad.app.data.Secret
import eg.masaad.app.util.Arabic
import eg.masaad.app.work.Scheduler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class RemindersFragment : Fragment() {

    private val app by lazy { requireActivity().application as MasaadApp }
    private val adapter = ReminderAdapter { r -> delete(r) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, saved: Bundle?): View =
        inflater.inflate(R.layout.fragment_reminders, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        view.findViewById<Button>(R.id.btn_add).setOnClickListener { ask() }

        viewLifecycleOwner.lifecycleScope.launch {
            app.db.reminders().pending().collectLatest { items ->
                adapter.items = items
                adapter.notifyDataSetChanged()
                view.findViewById<TextView>(R.id.empty).visibility =
                    if (items.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun ask() {
        val input = EditText(requireContext()).apply {
            hint = "هفكرك بإيه؟"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val now = LocalTime.now()
        AlertDialog.Builder(requireContext())
            .setTitle("تذكير جديد")
            .setView(input)
            .setPositiveButton("التالي") { _, _ ->
                val title = input.text.toString().trim()
                if (title.isNotEmpty()) pickTime(title)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun pickTime(title: String) {
        val now = LocalTime.now()
        TimePickerDialog(requireContext(), { _, h, m ->
            var at = LocalDateTime.of(LocalDate.now(), LocalTime.of(h, m))
            if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
            val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            viewLifecycleOwner.lifecycleScope.launch {
                val id = app.db.reminders().insert(ReminderEntity(title = Secret(title), atMillis = millis))
                val saved = app.db.reminders().byId(id) ?: ReminderEntity(id = id, title = Secret(title), atMillis = millis)
                Scheduler.scheduleReminder(requireContext(), saved)
            }
        }, now.hour, now.minute, false).show()
    }

    private fun delete(r: ReminderEntity) {
        viewLifecycleOwner.lifecycleScope.launch {
            app.db.reminders().delete(r)
            Scheduler.cancelReminder(requireContext(), r.id)
        }
    }

    private class ReminderAdapter(val onDelete: (ReminderEntity) -> Unit) : RecyclerView.Adapter<ReminderAdapter.VH>() {
        var items: List<ReminderEntity> = emptyList()

        class VH(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.title)
            val whenTv: TextView = v.findViewById(R.id.when_text)
            val del: ImageButton = v.findViewById(R.id.del)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.item_reminder, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val r = items[position]
            holder.title.text = r.title.v
            val t = java.time.Instant.ofEpochMilli(r.atMillis).atZone(ZoneId.systemDefault())
            holder.whenTv.text = Arabic.digits(t.format(DateTimeFormatter.ofPattern("EEEE d/M h:mm a", Locale("ar"))))
            holder.del.setOnClickListener { onDelete(r) }
        }
    }
}
