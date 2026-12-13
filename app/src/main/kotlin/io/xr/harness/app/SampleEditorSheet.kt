package io.xr.harness.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.xr.harness.core.SampleSchemaField
import io.xr.harness.ui.SampleDictOptions
import io.xr.harness.ui.SampleFormValues
import io.xr.harness.ui.SampleManagerViewModel
import io.xr.lab.shared.models.Sample
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 底部弹窗样品编辑器（ModalBottomSheet 单列滚动态，14 字段+扩展属性段）： create=空表单+编号自动预填（可改）+ext defaultValue
 * 仅新建预填；edit=样品现值回填（web openCreate/openEdit 同构）。 保存 saving 禁连点；sampleCode 空白→禁保存+内联红字（唯一必填）；
 * 保存失败（onResult=false）→弹窗内红字+onFail 分区红条双可视，弹窗保持打开可重试； 取消/滑动关（onClose）不算失败不挂红条。四码表/ext
 * 源由本弹窗自取（dictOptions/interfaceFields，同 code 不重拉）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SampleEditorSheet(
    viewModel: SampleManagerViewModel,
    editing: Sample?,
    onClose: () -> Unit,
    onFail: () -> Unit,
) {
  val categoryCode = viewModel.receipt.categoryCode
  val dicts by remember(categoryCode) { viewModel.dictOptions(categoryCode) }.collectAsState()
  val extFields = remember(categoryCode) { viewModel.interfaceFields(categoryCode) }
  val initKey = editing?.id ?: ""
  val (initialForm, initialExt) =
      remember(initKey) { sampleEditorInitial(viewModel, extFields, editing) }
  var form by remember(initKey) { mutableStateOf(initialForm) }
  var ext by remember(initKey) { mutableStateOf(initialExt) }
  var saving by remember { mutableStateOf(false) }
  var saveError by remember { mutableStateOf<String?>(null) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
    ) {
      Text(
          text = if (editing == null) "新建样品" else "编辑样品",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(vertical = 8.dp),
      )
      SampleEditorFields(
          form = form,
          dicts = dicts,
          codeError = if (form.sampleCode.trim().isEmpty()) "样品编号必填" else null,
          onForm = { form = it },
      )
      SampleMetaFields(form = form, onForm = { form = it })
      SampleExtFields(ext = ext, extFields = extFields, onExt = { ext = it })
      SampleEditorActions(
          saving = saving,
          saveError = saveError,
          saveEnabled = form.sampleCode.trim().isNotEmpty(),
          onClose = onClose,
          onSave = {
            saving = true
            saveError = null
            viewModel.save(form, ext, editing?.id) { ok ->
              saving = false
              if (ok) {
                onClose()
              } else {
                saveError = "保存失败，请重试"
                onFail()
              }
            }
          },
      )
    }
  }
}

/** 弹窗底部动作条（保存失败红字+取消/保存钮；saveEnabled=false 禁保存——sampleCode 唯一必填同构 web disabled）。 */
@Composable
private fun SampleEditorActions(
    saving: Boolean,
    saveError: String?,
    saveEnabled: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit,
) {
  saveError?.let {
    Text(
        text = it,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
  }
  Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
      horizontalArrangement = Arrangement.End,
  ) {
    TextButton(onClick = onClose) { Text(text = "取消") }
    Spacer(modifier = Modifier.width(12.dp))
    Button(onClick = onSave, enabled = saveEnabled && !saving) {
      Text(text = if (saving) "保存中…" else "保存")
    }
  }
  Spacer(modifier = Modifier.height(16.dp))
}

/**
 * 编辑器初值：edit=样品现值回填（可空字段落 ""，ext 照抄——web openEdit 同构）； create=空表单+编号自动预填（
 * `${commissionCode}-S(已有数+1)`，可手改）+ ext defaultValue 预填仅新建（web openCreate 同构）。
 */
private fun sampleEditorInitial(
    viewModel: SampleManagerViewModel,
    extFields: List<SampleSchemaField>,
    editing: Sample?,
): Pair<SampleFormValues, Map<String, String>> {
  val s = editing
  val form =
      if (s != null) {
        SampleFormValues(
            sampleCode = s.sampleCode,
            sampleName = s.sampleName.orEmpty(),
            model = s.model.orEmpty(),
            specification = s.specification.orEmpty(),
            grade = s.grade.orEmpty(),
            brand = s.brand.orEmpty(),
            manufacturer = s.manufacturer.orEmpty(),
            structuralPart = s.structuralPart.orEmpty(),
            representQuantity = s.representQuantity.orEmpty(),
            sampleQuantity = s.sampleQuantity.orEmpty(),
            batchNumber = s.batchNumber.orEmpty(),
            supplyUnit = s.supplyUnit.orEmpty(),
            arrivalDate = s.arrivalDate.orEmpty(),
            samplingDate = s.samplingDate.orEmpty(),
            remark = s.remark.orEmpty(),
        )
      } else {
        SampleFormValues(
            sampleCode = viewModel.nextSampleCode(),
            sampleName = "",
            model = "",
            specification = "",
            grade = "",
            brand = "",
            manufacturer = "",
            structuralPart = "",
            representQuantity = "",
            sampleQuantity = "",
            batchNumber = "",
            supplyUnit = "",
            arrivalDate = "",
            samplingDate = "",
            remark = "",
        )
      }
  val ext =
      if (s != null) {
        s.ext
      } else {
        extFields.mapNotNull { f -> f.defaultValue?.let { f.field to it } }.toMap()
      }
  return Pair(form, ext)
}

/** 编辑器头段：样品编号（唯一必填，缺→内联红字）+样品名称+四码表（2026-12-12 裁定 型号→规格→等级→牌号）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleEditorFields(
    form: SampleFormValues,
    dicts: SampleDictOptions,
    codeError: String?,
    onForm: (SampleFormValues) -> Unit,
) {
  SampleTextField(
      label = "样品编号 *",
      value = form.sampleCode,
      errorText = codeError,
      onValueChange = { onForm(form.copy(sampleCode = it)) },
  )
  SampleTextField(
      label = "样品名称",
      value = form.sampleName,
      onValueChange = { onForm(form.copy(sampleName = it)) },
  )
  DictSelectField(
      label = "型号",
      value = form.model,
      options = dicts.models,
      loading = dicts.loading,
      onValueChange = { onForm(form.copy(model = it)) },
  )
  DictSelectField(
      label = "规格",
      value = form.specification,
      options = dicts.specifications,
      loading = dicts.loading,
      onValueChange = { onForm(form.copy(specification = it)) },
  )
  DictSelectField(
      label = "等级",
      value = form.grade,
      options = dicts.grades,
      loading = dicts.loading,
      onValueChange = { onForm(form.copy(grade = it)) },
  )
  DictSelectField(
      label = "牌号",
      value = form.brand,
      options = dicts.brands,
      loading = dicts.loading,
      onValueChange = { onForm(form.copy(brand = it)) },
  )
}

/** 编辑器尾段：文本/日期/备注 8 字段（label/placeholder 照 web 正典；SampleEditorSheet 续段防 LongMethod）。 */
@Composable
private fun SampleMetaFields(form: SampleFormValues, onForm: (SampleFormValues) -> Unit) {
  SampleTextField(
      label = "生产厂家/产地",
      value = form.manufacturer,
      placeholder = "如：沙钢集团、海螺水泥",
      onValueChange = { onForm(form.copy(manufacturer = it)) },
  )
  SampleTextField(
      label = "结构部位",
      value = form.structuralPart,
      placeholder = "如：一层柱A-3",
      onValueChange = { onForm(form.copy(structuralPart = it)) },
  )
  SampleTextField(
      label = "代表数量",
      value = form.representQuantity,
      placeholder = "如：60t、200个",
      onValueChange = { onForm(form.copy(representQuantity = it)) },
  )
  SampleTextField(
      label = "样品数量",
      value = form.sampleQuantity,
      placeholder = "如 1 组 / 3 根",
      onValueChange = { onForm(form.copy(sampleQuantity = it)) },
  )
  SampleTextField(
      label = "出厂编号/批号",
      value = form.batchNumber,
      placeholder = "如 GB2024-0832",
      onValueChange = { onForm(form.copy(batchNumber = it)) },
  )
  SampleTextField(
      label = "供销单位",
      value = form.supplyUnit,
      onValueChange = { onForm(form.copy(supplyUnit = it)) },
  )
  SampleDateField(
      label = "进场日期",
      value = form.arrivalDate,
      onPick = { onForm(form.copy(arrivalDate = it)) },
  )
  SampleDateField(
      label = "取（制）样日期",
      value = form.samplingDate,
      onPick = { onForm(form.copy(samplingDate = it)) },
  )
  SampleTextField(
      label = "备注",
      value = form.remark,
      onValueChange = { onForm(form.copy(remark = it)) },
  )
}

/**
 * 扩展属性段（标题「扩展属性」；字段由报告名称界面 schema 驱动：type=="select" 且 options 非空→下拉，其余文本——web SampleManagerModal
 * ext 段同语义；空 schema=空面板不渲染）。下拉首项「—」清值；回显值不在选项集→追加显示（不静默丢值）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleExtFields(
    ext: Map<String, String>,
    extFields: List<SampleSchemaField>,
    onExt: (Map<String, String>) -> Unit,
) {
  if (extFields.isEmpty()) {
    return
  }
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
        text = "扩展属性",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp),
    )
    extFields.forEach { field ->
      val value = ext[field.field].orEmpty()
      val patch: (String) -> Unit = { onExt(ext + (field.field to it)) }
      if (field.type == "select" && field.options.isNotEmpty()) {
        var expanded by remember { mutableStateOf(false) }
        val displayOptions =
            if (value.isNotEmpty() && value !in field.options) {
              listOf(value) + field.options
            } else {
              field.options
            }
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
          OutlinedTextField(
              value = value,
              onValueChange = {},
              readOnly = true,
              label = { Text(text = field.label) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
          )
          ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(text = "—") },
                onClick = {
                  expanded = false
                  patch("")
                },
            )
            displayOptions.forEach { option ->
              DropdownMenuItem(
                  text = { Text(text = option) },
                  onClick = {
                    expanded = false
                    patch(option)
                  },
              )
            }
          }
        }
      } else {
        SampleTextField(label = field.label, value = value, onValueChange = patch)
      }
    }
  }
}

/** 文本字段（label/placeholder/错误红字；ReceiptScreens TextFieldField 同构，样品编辑器单列用）。 */
@Composable
private fun SampleTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    errorText: String? = null,
    placeholder: String? = null,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        singleLine = true,
        isError = errorText != null,
        placeholder = { placeholder?.let { Text(text = it) } },
        modifier = Modifier.fillMaxWidth(),
    )
    errorText?.let {
      Text(
          text = it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/**
 * 四码表纯下拉（2026-12-13 用户终裁「web 正典 DictSelect 纯下拉为准」——可输自由值形态退役，spec 2026-12-12
 * 「可输自由值兜底」条款随之翻转）：readOnly 展示+点选弹菜单（MenuAnchorType.PrimaryNotEditable）； 首项「——」清值（选中写空串，web
 * `<option value="">——</option>` 同语义）；既有值不在选项集→追加显示 不静默丢值（web `!known`
 * 同款）。码表源加载中→行内「加载中…」不渲染下拉区（web InlineLoading 同款门控）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DictSelectField(
    label: String,
    value: String,
    options: List<String>,
    loading: Boolean,
    onValueChange: (String) -> Unit,
) {
  if (loading) {
    Text(
        text = "$label 加载中…",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(text = label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      dictSelectItems(value, options).forEach { item ->
        DropdownMenuItem(
            text = { Text(text = item) },
            onClick = {
              expanded = false
              onValueChange(if (item == DICT_CLEAR_LABEL) "" else item)
            },
        )
      }
    }
  }
}

/** 「——」清值哨兵（web DictSelect 首项同款；选中写空串，不入码表/种子）。 */
internal const val DICT_CLEAR_LABEL = "——"

/**
 * 纯下拉菜单项序列：首项「——」清值哨兵+（既有值不在选项集且非空→追加显示该值）+码表选项全集。 JVM 单测锚（DictSelectItemsTest）——web DictSelect
 * 渲染面同构。
 */
internal fun dictSelectItems(value: String, options: List<String>): List<String> = buildList {
  add(DICT_CLEAR_LABEL)
  if (value.isNotEmpty() && value !in options) {
    add(value)
  }
  addAll(options)
}

/** 日期字段（只读框+覆盖点击层→Material3 DatePickerDialog；UTC 取日防时区翻日，ReceiptScreens DateField 同构）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleDateField(label: String, value: String, onPick: (String) -> Unit) {
  var showPicker by rememberSaveable { mutableStateOf(false) }
  Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(text = label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    // 只读框吞点击——透明覆盖层承接点选弹日期选择器
    Box(modifier = Modifier.matchParentSize().clickable { showPicker = true })
  }
  if (showPicker) {
    val initialMillis =
        remember(value) {
          runCatching {
            LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
          }
              .getOrNull()
        }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = { showPicker = false },
        confirmButton = {
          TextButton(
              onClick = {
                dateState.selectedDateMillis?.let { millis ->
                  onPick(
                      Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString(),
                  )
                }
                showPicker = false
              },
          ) {
            Text(text = "确定")
          }
        },
        dismissButton = { TextButton(onClick = { showPicker = false }) { Text(text = "取消") } },
    ) {
      DatePicker(state = dateState)
    }
  }
}
