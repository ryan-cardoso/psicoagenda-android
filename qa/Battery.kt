package pra.qa
import br.com.psicoagenda.domain.*
import br.com.psicoagenda.notify.*
import br.com.psicoagenda.backup.*
import java.io.File
import java.math.BigInteger
import java.time.*

private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""
private fun same(expected: Any?, actual: Any?) { check(expected == actual) { "esperado=$expected; observado=$actual" } }
private fun bad(action: ()->Any?) { check(runCatching(action).exceptionOrNull() != null) { "entrada inválida foi aceita" } }
private fun time(m: Int) = LocalTime.of(m / 60, m % 60)
private val base = LocalDate.of(2024, 1, 15)
private val utc = ZoneOffset.UTC

fun main(args: Array<String>) {
 val rows = mutableListOf<String>(); var total = 0; var passed=0
 fun run(group:String,i:Int,input:String,f:()->Unit) {
  total++; val e=runCatching(f).exceptionOrNull(); if(e==null) passed++
  rows += "{\"id\":$total,\"familia\":${quote(group)},\"cenario\":$i,\"entrada\":${quote(input)},\"status\":${quote(if(e==null) "passou" else "falhou")},\"mensagem\":${e?.let{quote(it.message ?: it.javaClass.simpleName)} ?: "null"}}"
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong()); val m=360+i*5; val length=10+i%80
   val a=Slot(d,time(m),length)
   val offset=when(i%4){0->length;1->length-1;2->-11;else->0}
   val b=Slot(if(i%4==3)d.plusDays(1) else d,time(m+offset),10)
   run("Conflito e limite de contato",i,"$a + $b") { val expected=i%4==1; same(expected,SchedulingRules.overlaps(a,b));same(expected,SchedulingRules.overlaps(b,a)) }
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong()); val length=10+(i*23)%231; val end=1440+(i%5)-2
   run("Duração e meia-noite",i,"$d fim=$end duração=$length") {
    val s=Slot(d,time(end-length),length)
    if(end>1440) bad { SchedulingRules.validateSlot(s) } else SchedulingRules.validateSlot(s)
    bad { Slot(d,time(600),if(i%2==0)9-i else 241+i) }
   }
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong());val start=410+i%47;val end=1010+i%60;val len=10+i%111
   val m=when(i%5){0->start;1->start+1;2->start-1;3->end-len;else->end-len+1}
   run("Jornada e bordas",i,"$d jornada=$start..$end início=$m duração=$len") {
    same(i%5 in listOf(0,1,3),SchedulingRules.withinWorkingHours(Slot(d,time(m),len),time(start),time(end)))
   }
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong());val start=410+i%43;val end=1000+i%123; val len=10+(i*17)%231; val limit=i%20
   val busy=(0 until (1+i%14)).map { j->Slot(if(j%5==4)d.plusDays(1) else d,time(380+(i*67+j*103)%700),10+(i*31+j*13)%121) }
   run("Sugestões vs oráculo minuto a minuto",i,"$d início=$start fim=$end duração=$len limite=$limit bloqueios=$busy") {
     val available=(start..(end-len)).filter { m->busy.none { x->x.date==d && m<x.endMinutes && m+len>x.startMinutes } }
     val expected=available.filter { m -> (m-1) !in available || (m-start)%30==0 }.take(limit).map(::time)
     same(expected,SchedulingRules.availableTimes(d,time(start),time(end),busy,limit,len))
   }
 }
 for(i in 0 until 100) {
   val d=LocalDate.of(2023+i%5,12,18+i%14); val count=listOf(0,5,10,15)[i%4];val step=1+(i/4)%2
   run("Recorrência semanal e quinzenal",i,"$d próximas=$count passo=$step") {
    val xs=SchedulingRules.weeklyDates(d,count,step);same(count+1,xs.size);same(d,xs.first());same(d.plusDays(7L*count*step),xs.last());check(xs.zipWithNext().all{(a,b)->java.time.temporal.ChronoUnit.DAYS.between(a,b)==7L*step});bad { SchedulingRules.weeklyDates(d,count,3+i) }
   }
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong()); val large=i>=90; val fee=if(large) Long.MAX_VALUE/2+i else 10_000L+i*53
   val statuses=listOf("REALIZADO","FALTOU","AGENDADO","CONFIRMADO","PENDENTE","CANCELADO"); val status=statuses[i%6]; val charged=i%2==1
   run("Financeiro: competência, saldo e limite de soma",i,"$d taxa=$fee status=$status cobrarFalta=$charged extremo=$large") {
    val window=FinancialRules.range(d,"MES"); val before=window.first.minusDays(1); val inside=window.second
    val receipts=if(large) listOf(FinancialReceipt(d,fee),FinancialReceipt(inside,fee)) else listOf(FinancialReceipt(d,100L+i),FinancialReceipt(inside,57),FinancialReceipt(before,700))
    val charges=listOf(FinancialCharge(d,fee,19,status,charged), FinancialCharge(before,555,0,"REALIZADO"),FinancialCharge(d,1,2,"REALIZADO"))
    if(large){
      val result=runCatching { FinancialRules.summarize(window,charges,receipts) }
      result.getOrNull()?.let{ check(it.receivedCents>=0) { "soma legítima acima de Long: total recebido ficou negativo (${it.receivedCents})" } }
    } else {
      val due=i%6==0 || (i%6==1 && charged);val pending=i%6 in 2..4;val balance=fee-19
      same(FinancialSummary(157L+i,if(due||pending)balance else 0L,if(due)balance else 0L),FinancialRules.summarize(window,charges,receipts))
    }
   }
 }
 for(i in 0 until 100) {
   val whole=1000+i*137;val cents=(i*29)%100
   val plain=whole.toString(); val decimal=cents.toString().padStart(2,'0'); val br=plain.dropLast(3)+"."+plain.takeLast(3)+","+decimal
   run("Real brasileiro: parse, formato e entradas inválidas",i,"R$ $br") {
    val expected=100L*whole+cents;same(expected,MoneyRules.parseCents("  R$ $br  "));same(expected,MoneyRules.parseCents("$plain.$decimal"));same(expected,MoneyRules.parseCents(MoneyRules.formatCents(expected)))
    bad{MoneyRules.parseCents("-$br")};bad{MoneyRules.parseCents("$plain,${decimal}7")};bad{MoneyRules.parseCents("$plain;${decimal}")}
   }
 }
 for(i in 0 until 100) {
   val zone=listOf("America/Sao_Paulo","America/New_York","Europe/Lisbon","Asia/Kathmandu")[i%4];val z=ZoneId.of(zone)
   val d=base.plusDays((i*7).toLong()); val hour=(i*13)%24;val minute=(i*19)%60;val lead=(i*17)%1441;val t=d.atTime(hour,minute)
   run("Lembrete: fuso, antecedência e virada de dia",i,"$t zona=$z antecedência=$lead") {
    val localAsUtc=t.toEpochSecond(utc)*1000;val offset=z.rules.getOffset(t).totalSeconds*1000L
    val expected=localAsUtc-offset-lead*60_000L
    same(expected,ReminderTime.alarmEpochMillis(t.toString(),lead,z)); bad { ReminderTime.alarmEpochMillis(t.toString(),1441+i,z) }
   }
 }
 for(i in 0 until 100) {
   val d=base.plusDays(i.toLong());val now=d.atStartOfDay().toInstant(utc).toEpochMilli();val lead=5+(i*11)%176;val cap=1+(i*17)%80
   val ids=listOf("Aa","BB")+(2..95).map { "id-$i-$it" }
   val slots=ids.mapIndexed { j,id->ReminderSlot(id,d.plusDays((1+j/28).toLong()).toString(),time(420+(j*23)%800).toString(),listOf("AGENDADO","CONFIRMADO","PENDENTE","CANCELADO","REALIZADO")[j%5]) }
   run("Plano: filtros, ordenação, colisão e limite",i,"$d máximo=$cap antecedência=$lead") {
    val expected=slots.filterIndexed{j,_->j%5<3}.map { val t="${it.date}T${it.time}";val m=LocalDateTime.parse(t).toEpochSecond(utc)*1000-lead*60_000L;t to m }.sortedBy{it.second}.take(cap)
    val actual=ReminderPlan.plan(slots.reversed()+ReminderSlot("bad",d.toString(),"invalid","AGENDADO")+ReminderSlot("far",d.plusDays(90).toString(),"08:00","PENDENTE"),lead,now,utc,cap)
    same(expected, actual.map{it.slot to it.at});same(actual.size,actual.map{it.code}.toSet().size);check(actual.all{it.lead==lead});bad{ReminderPlan.plan(slots,4,now,utc,cap)}
   }
 }
 for(i in 0 until 100) {
   val stamp=1_705_000_000_000L+i*36_013;val files=(0..4).map{File("auto_${stamp+it}_caso-$i.psa_local")};val index=i%4
   run("Backup: fallback, integridade e cadência",i,"$stamp primeira cópia válida=$index") {
    val bytes=ByteArray(3+i*13){j->(j*29+i*227).toByte()};val hash=BackupDigest.of(bytes);BackupDigest.requireMatches(hash,bytes)
    val changed=bytes.clone();changed[i%changed.size]=(changed[i%changed.size].toInt() xor 1).toByte();bad{BackupDigest.requireMatches(hash,changed)}
    val seen=mutableListOf<File>();val chosen=LocalBackupSelector.latestValid(files){file->seen.add(file);if(file!=files[index])throw IllegalArgumentException("de teste");"ok"}
    same(files[index] to "ok",chosen);same(files.reversed().take(5-index),seen)
    same(stamp+5,AutoBackupCadence.nextFilenameTimestamp(stamp-1,files));same(false,AutoBackupCadence.canSkip(stamp-1,stamp,true));same(true,AutoBackupCadence.canSkip(stamp,stamp-1,true))
   }
 }
 check(total==1000)
 File(args.single()).writeText("[\n"+rows.joinToString(",\n")+"\n]\n")
 println("PsicoAgenda: $passed/$total aprovados, ${total-passed} falhas")
}
