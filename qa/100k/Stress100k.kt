package pra.qa
import br.com.psicoagenda.domain.*
import br.com.psicoagenda.notify.*
import br.com.psicoagenda.backup.*
import java.io.File
import java.math.BigInteger
import java.time.*
import java.util.Random

private val zero = LocalDate.of(1996, 1, 1)
private val cap = BigInteger.valueOf(Long.MAX_VALUE)
private val utc = ZoneOffset.UTC
private fun minute(n: Int) = LocalTime.of(n / 60, n % 60)
private fun good(expected: Any?, actual: Any?) = check(expected == actual) { "expected=$expected actual=$actual" }
private fun invalid(f: () -> Any?) { check(runCatching(f).isFailure) { "invalid input accepted" } }
private fun positiveSum(xs: Iterable<Long>): Long = xs.fold(BigInteger.ZERO) { a, n -> a + BigInteger.valueOf(n.coerceAtLeast(0)) }.min(cap).toLong()
private fun escape(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

fun main(args: Array<String>) {
 val dest=File(args.single()); var tested=0; var passed=0; val seen=HashSet<String>()
 dest.bufferedWriter().use { out ->
  out.write("id\tfamilia\tentrada\tresultado\terro\n")
  fun run(name:String, input:String, body:()->Unit) {
   check(seen.add("$name/$input")) { "duplicate scenario $name/$input" }
   val e=runCatching(body).exceptionOrNull();tested++; if(e==null)passed++
   out.write("$tested\t$name\t${escape(input)}\t${if(e==null) "passou" else "falhou"}\t${escape(e?.message ?: "")}\n")
  }
  fun family(name:String,f:(Int)->Unit) {
   val previous=passed; repeat(10_000,f); println("$name\t${passed-previous}\t${10_000-passed+previous}")
  }
  family("conflito") { i ->
   val d=zero.plusDays(i.toLong());val a=360+(i*47)%640;val len=10+(i*19)%221;val off=(i*31)%367-130;val bn=10+(i*11)%231
   val first=Slot(d,minute(a),len);val second=Slot(if(i%7==0)d.plusDays(1) else d,minute(a+off),bn)
   val overlap=first.date==second.date && ((a until a+len).any { it in a+off until a+off+bn })
   run("conflito","$d/$a/$len/$off/$bn") { good(overlap,SchedulingRules.overlaps(first,second));good(overlap,SchedulingRules.overlaps(second,first)) }
  }
  family("jornada") { i ->
   val s=420+i/150;val e=960+i%150;val len=10+i%229;val at=listOf(s-1,s,e-len,e-len+1)[i%4]
   run("jornada","$s/$e/$len/$at") { val slot=Slot(zero,minute(at),len);good(i%4 in listOf(1,2),SchedulingRules.withinWorkingHours(slot,minute(s),minute(e)));invalid{Slot(zero,minute(s),9-i)} }
  }
  family("recorrencia") { i ->
   val d=zero.plusDays(i.toLong());val next=listOf(0,5,10,15)[i%4];val interval=1+(i/4)%2
   run("recorrencia","$d/$next/$interval") { val dates=SchedulingRules.weeklyDates(d,next,interval);good((0..next).map { LocalDate.ofEpochDay(d.toEpochDay()+it*interval*7L) },dates);invalid { SchedulingRules.weeklyDates(d,next,3+i) } }
  }
  family("horarios_livres") { i ->
   val d=zero.plusDays(i.toLong());val start=420+i%60;val end=900+i%301;val length=10+i%231;val limit=i%22
   val rng=Random(i+1234L);val blocks=List(i%9){k->Slot(if(k%4==3)d.plusDays(1) else d,minute(360+rng.nextInt(830)),10+rng.nextInt(110))}
   run("horarios_livres","$d/$start/$end/$length/$limit/$blocks") {
    val free=(start..end-length).filter { m->blocks.none { b->b.date==d && m < b.endMinutes && m+length > b.startMinutes } }.toSet()
    good(free.filter { (it-1) !in free || (it-start)%30==0 }.sorted().take(limit).map(::minute),SchedulingRules.availableTimes(d,minute(start),minute(end),blocks,limit,length))
   }
  }
  family("valores_br") { i ->
   val cents=(i*13937L+1);val whole=cents/100;val frac=(cents%100).toString().padStart(2,'0');val thousands=whole.toString().reversed().chunked(3).joinToString(".").reversed();val br="$thousands,$frac"
   run("valores_br",br) { good(cents,MoneyRules.parseCents("R$ $br"));good(cents,MoneyRules.parseCents("$whole.$frac"));good(cents,MoneyRules.parseCents(MoneyRules.formatCents(cents)));invalid { MoneyRules.parseCents("-$br") };invalid { MoneyRules.parseCents("${whole},${frac}4") } }
  }
  family("financeiro_resumo") { i ->
   val d=zero.plusDays(i.toLong());val paid=17L+(i*17)%50000;val fee=if(i%5==0) Long.MAX_VALUE-i else 20_000L+(i*373)%1000000;val status=listOf("REALIZADO","FALTOU","AGENDADO","CONFIRMADO","PENDENTE","CANCELADO")[i%6];val charged=i%3==0
   val due=status=="REALIZADO" || status=="FALTOU" && charged;val eligible=due || status in listOf("AGENDADO","CONFIRMADO","PENDENTE")
   val charges=listOf(FinancialCharge(d,fee,paid,status,charged),FinancialCharge(d,fee,0,"REALIZADO"),FinancialCharge(d.minusDays(1),fee,0,"REALIZADO"))
   val receipts=listOf(FinancialReceipt(d,fee),FinancialReceipt(d,paid),FinancialReceipt(d.plusDays(1),fee))
   val balance=(fee-paid).coerceAtLeast(0);val expected=FinancialSummary(positiveSum(listOf(fee,paid)),positiveSum(listOf(fee,if(eligible)balance else 0L)),positiveSum(listOf(fee,if(due)balance else 0L)))
   run("financeiro_resumo","$d/$paid/$fee/$status/$charged") { good(expected,FinancialRules.summarize(d to d,charges,receipts)) }
  }
  family("fechamento_mensal") { i ->
   val month=YearMonth.of(1996,1).plusMonths((i%720).toLong());val d=month.atDay(1+i%28);val fee=10_000L+i*13;val before=i*7L;val inside=1L+i%289;val after=i*3L+20
   val rows=listOf(ClosingReceipt("a",month.atDay(1).minusDays(1),before),ClosingReceipt("a",d,inside),ClosingReceipt("a",month.atEndOfMonth().plusDays(1),after),ClosingReceipt("b",d,99))
   val charge=ClosingCharge("a",d,fee,"REALIZADO",false);val balance=(fee-before-inside).coerceAtLeast(0)
   run("fechamento_mensal","$d/$fee/$before/$inside/$after") { good(FinancialSummary(inside+99,balance,balance),FinancialRules.closing(month,listOf(charge),rows)); good(month.atDay(1) to month.atEndOfMonth(),FinancialRules.range(d,"MES")) }
  }
  family("fuso_reinicio") { i ->
   val zone=ZoneId.of(listOf("America/Sao_Paulo","Europe/Lisbon","Asia/Kathmandu","America/New_York")[i%4]);val d=zero.plusDays(i.toLong());val t=d.atTime(12,(i*13)%60);val lead=(i*23)%1441
   val expected=(t.toEpochSecond(utc)-zone.rules.getOffset(t).totalSeconds)*1000L-60000L*lead
   run("fuso_reinicio","$t/$zone/$lead") { good(expected,ReminderTime.alarmEpochMillis(t.toString(),lead,zone));good(expected,ReminderTime.futureBootAlarm(t.toString(),lead,0,expected-1,zone));good(null,ReminderTime.futureBootAlarm(t.toString(),lead,0,expected,zone));good(false,ReminderTime.shouldDeliver(expected+60000L*lead,expected+60000L*lead)) }
  }
  family("plano_lembretes") { i ->
   val d=zero.plusDays(i.toLong());val lead=5+(i*31)%176;val limit=1+i%18;val base=d.atStartOfDay().toInstant(utc).toEpochMilli();val active=listOf("AGENDADO","CONFIRMADO","PENDENTE")
   val slots=List(24) { k->val date=d.plusDays((k%4+1).toLong());val t=minute(430+(k*123+i*29)%840);ReminderSlot(when(k){0->"Aa";1->"BB";else->"v$k"},date.toString(),t.toString(),if(k<2 || (k+i)%4!=0)active[k%3] else "CANCELADO") }
   run("plano_lembretes","$d/$lead/$limit") {
    val expected=slots.filter { it.status in active }.map { val s="${it.date}T${it.time}";s to (LocalDateTime.parse(s).toInstant(utc).toEpochMilli()-lead*60_000L) }.sortedBy { it.second }.take(limit)
    val actual=ReminderPlan.plan(slots.reversed()+ReminderSlot("far",d.plusDays(90).toString(),"09:00","PENDENTE"),lead,base,utc,limit)
    good(expected,actual.map{it.slot to it.at});good(actual.size,actual.map{it.code}.toSet().size);check(actual.all{it.lead==lead})
   }
  }
  family("backup") { i ->
   val stamp=1_700_000_000_000L+i*156871;val n=(i*23)%2000+4;val data=ByteArray(n){k->(k*79+i*11).toByte()};data[0]=i.toByte();data[1]=(i shr 8).toByte();val changed=data.copyOf();val j=(i*13)%n;changed[j]=(changed[j].toInt() xor 4).toByte();val pos=i%5
   val files=(0..4).map { File("auto_${stamp+it}_caso.psa_local") }
   run("backup","$stamp/$n/$j/$pos") { val sum=BackupDigest.of(data);BackupDigest.requireMatches(sum,data);invalid { BackupDigest.requireMatches(sum,changed) };val visit=ArrayList<File>();val (result,_)=LocalBackupSelector.latestValid(files.reversed()){f->visit.add(f);if(f!=files[pos])error("invalida") else "ok"};good(files[pos],result);good(files.asReversed().take(5-pos),visit);good(stamp+5,AutoBackupCadence.nextFilenameTimestamp(stamp-1,files));good(false,AutoBackupCadence.canSkip(stamp-1,stamp,true)) }
  }
 }
 good(100_000,tested);println("TOTAL\t$tested\t$passed\t${tested-passed}");if(passed!=tested)kotlin.system.exitProcess(1)
}
