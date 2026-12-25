package com.keendult.pour.test.data

/** '해본 것'의 열두 가지. 앞에서부터 권함 */
enum class Feat(val title: String, /** 처음 해봤을 때 */ val did: String, /** 권할 때 한 줄 */ val about: String) {
    RECIPE("레시피로 내리기", "레시피로 처음 내려 봤어요", "저울이 언제, 얼마나 부을지 알려 줘요"),
    BOOK("책처럼 보기", "책처럼 보며 내려 봤어요", "저울 없이 단계만 보며 내려요"),
    TASTE("맛 평가", "맛을 처음 적어 봤어요", "고르면 다음 분쇄도를 알려 줘요"),
    BEAN("원두 등록", "첫 원두를 등록했어요", "남은 양과 마시기 좋은 때를 알려 줘요"),
    WATER("물 고르기", "물을 골라 봤어요", "어떤 물이 잘 맞았는지 남아요"),
    PORTION("소분하기", "원두를 소분해 봤어요", "한 잔씩 담고 라벨까지 뽑아요"),
    GRIND("입자 분석", "입자를 분석해 봤어요", "사진 한 장으로 갈린 크기를 측정해요"),
    NOTES("노트 맞히기", "노트를 맞혀 봤어요", "마신 맛을 로스터리 노트와 견줘요"),
    COMPARE("기록 비교", "기록을 비교해 봤어요", "두 추출이 어디서 달랐는지 봐요"),
    MINE("내 레시피", "내 레시피를 만들었어요", "내 순서와 물 양으로 저장해요"),
    PEOPLE("커뮤니티", "커뮤니티를 둘러봤어요", "이번 주 챌린지와 순위를 봐요"),
    CUPPING("커핑", "커핑을 해봤어요", "여러 원두를 나란히 맛보고 적어요");

    companion object {
        /** 이미 남아 있는 것으로 알 수 있는 것들 */
        fun from(records: List<Record>, beans: List<Bean>, mine: Boolean, grinds: Boolean, cuppings: Boolean) = buildSet {
            for (r in records) {
                if (r.fromBook) add(BOOK) else if (!r.demo && !r.halted && r.steps.isNotEmpty()) add(RECIPE)
                if (r.rating > 0 || r.acid != null || r.body != null) add(TASTE)
                if (r.waterId != null) add(WATER)
            }
            if (beans.isNotEmpty()) add(BEAN); if (beans.any { it.packs.isNotEmpty() }) add(PORTION)
            if (mine) add(MINE); if (grinds) add(GRIND); if (cuppings) add(CUPPING)
        }
    }
}
