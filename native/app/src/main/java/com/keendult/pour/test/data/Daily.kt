package com.keendult.pour.test.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 커피 알쓸신잡 한 문제. 해외 논문과 해외 자료로만 만듦. [ok] = 맞는 답(0 또는 1) */
class Quiz(val q: String, val a: List<String>, val ok: Int, val why: String, val src: String, val url: String)

/** 순서는 뒤에 더하기만 함: 모은 카드 수로 오늘 문제를 고르므로 */
val QUIZZES = listOf(
    Quiz("원두를 얼려서 갈면 가루는 어떻게 될까요?", listOf("더 곱고 고르게 갈려요", "더 굵고 들쭉날쭉해요"), 0, "차가운 원두일수록 더 잘게, 더 고르게 부서졌어요. 얼린 원두를 바로 갈 때는 분쇄도를 살짝 굵게 해 보세요.", "Scientific Reports, 2016", "https://www.nature.com/articles/srep24483"),
    Quiz("갈기 전에 원두에 물을 한두 방울 묻히면?", listOf("가루가 더 많이 날려요", "정전기가 줄어요"), 1, "원두가 부서질 때 생기는 정전기가 물 덕분에 줄어서, 가루가 덜 뭉쳐요.", "Matter, 2023", "https://www.eurekalert.org/news-releases/1009566"),
    Quiz("커피 열매 하나에는 씨앗이 보통 몇 개 들어 있을까요?", listOf("한 개", "두 개"), 1, "보통 두 개가 마주 보고 자라요. 가끔 하나만 동그랗게 자란 것을 피베리라고 불러요.", "Peet's Coffee", "https://www.peets.com/blogs/peets/what-is-a-peaberry"),
    Quiz("물줄기가 끊어지지 않는 만큼만 높이서 부으면?", listOf("가루가 더 잘 섞여요", "가루가 덜 섞여요"), 0, "굵은 물줄기가 가루를 파고들면서 잘 섞여 커피가 진해졌어요. 너무 높아서 물줄기가 방울로 끊어지면 오히려 덜 섞여요.", "Physics of Fluids, 2025", "https://publishing.aip.org/publications/latest-content/coffee-too-weak-try-this/"),
    Quiz("진하기를 똑같이 맞추면 87℃와 93℃로 내린 커피는?", listOf("맛이 크게 달라요", "맛이 거의 비슷해요"), 1, "분쇄도와 시간을 바꿔 진하기와 추출 정도를 같게 맞췄더니, 물 온도만으로는 맛 차이가 작았어요.", "Scientific Reports, 2020", "https://www.nature.com/articles/s41598-020-73341-4"),
    Quiz("1908년 첫 종이 필터는 무엇으로 만들었을까요?", listOf("공책에 끼운 압지", "신문지"), 0, "독일의 멜리타 벤츠가 아들 공책에 있던 압지를 구멍 뚫은 놋그릇에 깔아 만들었어요. 압지는 잉크를 빨아들이는 종이예요.", "독일 특허상표청", "https://www.dpma.de/english/our_office/publications/ingeniouswomen/110jahrekaffeefilter/index.html"),
    Quiz("세계 최초의 웹캠이 비추던 것은?", listOf("연구실 고양이", "커피 포트"), 1, "1991년 케임브리지 대학 연구원들이 커피가 남았는지 자리에서 보려고 카메라를 달았어요.", "케임브리지 대학교", "https://www.cl.cam.ac.uk/coffee/qsf/timeline.html"),
    Quiz("아라비카는 어떻게 생겨난 품종일까요?", listOf("두 커피나무가 자연스럽게 섞였어요", "사람이 골라 교배했어요"), 0, "로부스타와 유게니오이데스의 조상이 수십만 년 전에 저절로 섞여 태어났어요.", "Nature Genetics, 2024", "https://www.ncbi.nlm.nih.gov/pmc/articles/PMC11018527/"),
    Quiz("케멕스를 만든 사람의 직업은?", listOf("바리스타", "화학자"), 1, "화학자 페터 슐룸봄이 1941년에 내놓았어요. 뉴욕 현대미술관도 한 점을 갖고 있어요.", "뉴욕 현대미술관", "https://www.moma.org/collection/works/1847"),
    Quiz("같은 라떼를 흰 잔과 투명한 잔에 담으면?", listOf("흰 잔이 더 진하게 느껴져요", "투명한 잔이 더 진하게 느껴져요"), 0, "흰 잔에서는 커피 색이 더 짙어 보여서 맛도 더 진하게 느끼는 것 같다고 연구진은 설명했어요.", "Flavour, 2014", "https://link.springer.com/article/10.1186/2044-7248-3-10"),
    Quiz("디카페인은 언제 카페인을 뺄까요?", listOf("볶은 다음", "볶기 전 생두일 때"), 1, "초록색 생두일 때 먼저 카페인을 빼고, 그다음에 볶아요.", "USC Illumin", "https://illumin.usc.edu/where-does-my-decaf-come-from/"),
    Quiz("찬물로 우린 커피와 뜨거운 커피의 pH는?", listOf("거의 비슷해요", "찬물 쪽이 훨씬 덜 셔요"), 0, "둘 다 4.85에서 5.13 사이였어요. 다만 산의 전체 양은 뜨겁게 내린 쪽이 더 많았어요.", "Scientific Reports, 2018", "https://www.ncbi.nlm.nih.gov/pmc/articles/PMC6207714/"),
    Quiz("커피를 가장 많이 생산하는 나라는?", listOf("에티오피아", "브라질"), 1, "브라질이 1위, 베트남이 2위예요. 두 나라를 합치면 세계 생산량의 절반쯤 돼요.", "유엔 식량농업기구", "https://www.fao.org/coffee/en/"),
    Quiz("커피꽃 꿀에 든 카페인은 벌에게 어떤 일을 할까요?", listOf("꽃 향기를 더 잘 기억하게 해요", "벌을 쫓아내요"), 0, "카페인이 든 꿀을 먹은 벌은 하루 뒤에도 그 향기를 기억하는 수가 세 배쯤 많았어요.", "Science, 2013", "https://www.ncl.ac.uk/press/articles/archive/2013/03/bees-get-a-buzz-from-caffeine.html"),
    Quiz("커피 방울이 마르면 왜 가장자리만 진할까요?", listOf("가운데가 먼저 말라서", "커피 알갱이가 가장자리로 흘러서"), 1, "가장자리에서 물이 마르면 안쪽 물이 그 자리를 채우러 흘러가면서 알갱이까지 데려가요.", "Nature, 1997", "https://www.nature.com/articles/39827.pdf"),
    Quiz("커피 맛을 더 잘 뽑아내는 물속 성분은?", listOf("마그네슘", "나트륨"), 0, "계산해 보니 마그네슘이 커피 성분을 가장 잘 붙잡았어요. 나트륨은 효과가 작았어요.", "배스 대학교, 2014", "https://researchportal.bath.ac.uk/en/publications/the-role-of-dissolved-cations-in-coffee-extraction/"),
    Quiz("우주에서 처음 에스프레소를 마신 해는?", listOf("1969년", "2015년"), 1, "국제우주정거장에서 이탈리아 우주인 사만타 크리스토포레티가 무중력 컵으로 마셨어요.", "Space.com", "https://www.space.com/29301-astronaut-boldly-brews-space-coffee.html"),
    Quiz("원두를 갈 때 빠져나오는 가스는 대부분 무엇일까요?", listOf("이산화탄소", "산소"), 0, "측정해 보니 87%가 이산화탄소였어요. 뜸 들일 때 부풀어 오르는 것도 이 가스 때문이에요.", "취리히 응용과학대, 2017", "https://digitalcollection.zhaw.ch/bitstream/11475/12175/2/2017_Smrke-etal_Roasted-coffe-degassing-time-resolved-gravimetry.pdf"),
    Quiz("같은 그라인더로 갈면 산지에 따라 가루 크기가 다를까요?", listOf("산지마다 크게 달라요", "거의 다르지 않아요"), 1, "산지와 가공 방법이 달라도 가루 크기의 분포는 비슷했어요. 차이를 만든 건 원두의 온도였어요.", "Scientific Reports, 2016", "https://www.nature.com/articles/srep24483"),
)

/** 날짜 이름. 백업에 이대로 적음 */
fun dayKey(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))
fun dayName(t: Long): String = SimpleDateFormat("M월 d일 EEEE", Locale.KOREAN).format(Date(t))

/** 모은 카드. 날짜와 그날 고른 답 */
class Cards(val got: Map<String, Int>) {
    fun has(now: Long) = dayKey(now) in got
    /** 오늘 문제: 지금까지 모은 만큼 다음 것. 하루 빠져도 건너뛰지 않고, 다 풀면 처음부터 */
    fun quiz(now: Long) = dayKey(now).let { d -> QUIZZES[got.keys.count { it < d } % QUIZZES.size] }
    /** 이번 주(월~일)에 모은 수 */
    fun week(now: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = today0(now) }; c.add(Calendar.DAY_OF_MONTH, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7))
        val from = dayKey(c.timeInMillis); val to = dayKey(now); return got.keys.count { it in from..to }
    }
}

/** 첫 걸음: 저울 안내, 첫 레시피, 원두 등록 */
class Steps(val guide: Boolean, val brew: Boolean, val bean: Boolean) { val all get() = listOf(guide, brew, bean); val next get() = all.indexOf(false) }

/** 아직 처음인 사람: 오늘 전에 내린 것이 없음 (체험 저울은 안 셈) */
fun firstDays(records: List<Record>, now: Long) = records.none { !it.demo && it.date < today0(now) }
/** 레시피를 따라 내려 봤는지 */
fun List<Record>.followed() = any { !it.demo && (it.fromBook || it.steps.isNotEmpty()) }

/** 다음 커피에서 해 볼 것: 마지막에 따라 내린 레시피에서 지난번에 아쉬웠던 것. 따라 내린 적이 없으면 null */
fun nextGoal(records: List<Record>, recipes: List<Recipe>): Goal? =
    records.filter { !it.demo && it.steps.isNotEmpty() }.sortedByDescending { it.date }.firstNotNullOfOrNull { r -> recipes.find { it.name == r.name } }?.let { Goal.offers(it, records).firstOrNull() }

/** 카드의 원두 줄 */
fun Bean.today(): String = when (status()) {
    St.RESTING -> (rest - age()).let { if (it == 1) "내일이면 마시기 좋아요" else "${it}일 뒤면 마시기 좋아요" }
    St.OLD -> "맛이 더 옅어지기 전에 마셔요"
    else -> if (roast == null) "오늘도 한 잔 내려 볼까요?" else if (age() == rest) "오늘부터 마시기 좋아요" else (peak - age()).let { if (it <= 3) "마시기 좋은 날이 얼마 안 남았어요" else "지금 마시기 좋아요" }
}
