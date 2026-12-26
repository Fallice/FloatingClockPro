package com.floating.clock.ui.theme

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import com.floating.clock.BillingManager
import com.floating.clock.ProTrialManager
import com.floating.clock.data.ClockConfig
import com.floating.clock.data.ClockSkin

val LocalClockSkin = compositionLocalOf { ClockSkin.OBSIDIAN_DARK }

fun resolveEffectiveClockSkin(
    config: ClockConfig,
    systemDark: Boolean,
    hasEffectivePro: Boolean
): ClockSkin {
    val chosen = if (config.themeMode == "system") {
        if (systemDark) ClockSkin.fromId(config.darkSkinId) else ClockSkin.fromId(config.lightSkinId)
    } else {
        ClockSkin.fromId(config.manualSkinId)
    }
    return if (chosen.isPro && !hasEffectivePro) {
        if (chosen.isDark) ClockSkin.OBSIDIAN_DARK else ClockSkin.PORCELAIN_LIGHT
    } else {
        chosen
    }
}

fun hasEffectiveProAccess(context: Context): Boolean {
    val lifetime = BillingManager.getInstance(context).isAdFree.value
    val trial = ProTrialManager.getInstance(context).isTrialActive.value
    return lifetime || trial
}

fun ClockSkin.localizedName(strings: AppStrings): String {
    val extra = getProSkinStrings(strings.languageCode)
    return when (this) {
        ClockSkin.OBSIDIAN_DARK -> strings.skinNameDark
        ClockSkin.PORCELAIN_LIGHT -> strings.skinNameLight
        ClockSkin.RACING_CRIMSON -> extra.skinRacingCrimsonName
    }
}

data class ProSkinStrings(
    val skinRacingCrimsonName: String,
    val skinRacingCrimsonSub: String,
    val skinObsidianSub: String,
    val skinPorcelainSub: String,
    val skinFollowSystemTitle: String,
    val skinFollowSystemSub: String,
    val skinGroupDark: String,
    val skinGroupLight: String,
    val skinBasicTag: String,
    val skinPreviewTitle: String,
    val skinPreviewBuyProBtn: String,
    val skinPreviewWatchVideoBtn: String,
    val proModalTitle: String,
    val proLifetimeCardTitle: String,
    val proLifetimeBadge: String,
    val proOrTryFreeDivider: String,
    val proCurrentTrialDivider: String,
    val proTrialWatchTitle: String,
    val proTrialWatchSub: String,
    val proTrialActiveStatus: String,
    val proTrialActiveHint: String,
    val proTrialLoadingAd: String,
    val proTrialAdUnavailable: String,
    val proTrialUnlockedToast: String,
    val homeCloseAdBtn: String,
    val closeAdModalTitle: String,
    val closeAdModalDesc: String,
    val homeTrialBannerPrefix: String,
    val proFreeTrialStatus: String,
    val proLifetimeActiveStatus: String,
    val proOwnedStatusTitle: String = "Your Entitlement Status",
    val proOwnedRestoreHint: String = "No need to pay again. Restore anytime on a new device.",
    val proUnlockedBenefit1: String = "Banner Ads Permanently Removed",
    val proUnlockedBenefit1Desc: String = "Clean, distraction-free experience.",
    val proUnlockedBenefit2: String = "Lifetime PRO & Badge Enabled",
    val proUnlockedBenefit2Desc: String = "Clean view for floating clock and StandBy.",
    val proUnlockedBenefit3: String = "All Exclusive Themes Unlocked",
    val proUnlockedBenefit3Desc: String = "Restore anytime across devices, no renewal."
)

private val EnProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Ceramic white bezel · Crimson telemetry",
    skinObsidianSub = "Classic anodized obsidian · Emerald sync",
    skinPorcelainSub = "Clean frosted ceramic · Crisp contrast",
    skinFollowSystemTitle = "Follow System",
    skinFollowSystemSub = "Switch between your selected dark & light skins",
    skinGroupDark = "DARK SKINS",
    skinGroupLight = "LIGHT SKINS",
    skinBasicTag = "FREE",
    skinPreviewTitle = "PRO Skin Preview",
    skinPreviewBuyProBtn = "Unlock All with PRO",
    skinPreviewWatchVideoBtn = "Watch Video · Try 24h",
    proModalTitle = "Upgrade PRO",
    proLifetimeCardTitle = "PRO Lifetime",
    proLifetimeBadge = "BEST",
    proOrTryFreeDivider = "OR TRY FOR FREE",
    proCurrentTrialDivider = "ACTIVE TRIAL",
    proTrialWatchTitle = "Watch 1 Video · Try 24 Hours",
    proTrialWatchSub = "Hide banner ads & unlock PRO skins for 24h",
    proTrialActiveStatus = "PRO Trial Active",
    proTrialActiveHint = "Ads & PRO skins return after expiry · Upgrade anytime",
    proTrialLoadingAd = "Loading video...",
    proTrialAdUnavailable = "Video not ready yet, please try again shortly",
    proTrialUnlockedToast = "24-hour PRO trial activated!",
    homeCloseAdBtn = "Remove Ads",
    closeAdModalTitle = "Go Ad-Free & Try PRO",
    closeAdModalDesc = "Watch one short video to hide banner ads and try every PRO skin for 24 hours, or unlock lifetime access once.",
    homeTrialBannerPrefix = "Ad-Free Trial",
    proFreeTrialStatus = "Free Trial",
    proLifetimeActiveStatus = "LIFETIME ACTIVE"
)

private val ZhCnProSkin = ProSkinStrings(
    skinRacingCrimsonName = "红黑竞速",
    skinRacingCrimsonSub = "陶瓷白框 · 深黑网格 · 竞速红读秒",
    skinObsidianSub = "经典曜石黑 · 翡翠高精度光效",
    skinPorcelainSub = "极简晨光白 · 清晰日间读数",
    skinFollowSystemTitle = "跟随系统",
    skinFollowSystemSub = "开启后按系统深浅自动切换你选定的明暗皮肤",
    skinGroupDark = "暗色系皮肤",
    skinGroupLight = "浅色系皮肤",
    skinBasicTag = "基础",
    skinPreviewTitle = "PRO 皮肤预览",
    skinPreviewBuyProBtn = "购买 PRO 永久解锁",
    skinPreviewWatchVideoBtn = "看视频试用 24 小时",
    proModalTitle = "升级 PRO",
    proLifetimeCardTitle = "PRO 永久版",
    proLifetimeBadge = "推荐",
    proOrTryFreeDivider = "或先免费体验",
    proCurrentTrialDivider = "当前体验状态",
    proTrialWatchTitle = "看 1 条视频 · 体验 24 小时",
    proTrialWatchSub = "临时关闭底部横幅并解锁全部 PRO 皮肤",
    proTrialActiveStatus = "PRO 体验剩余",
    proTrialActiveHint = "到期后自动恢复横幅 · 随时可升级永久版",
    proTrialLoadingAd = "视频加载中...",
    proTrialAdUnavailable = "视频暂未就绪，请稍后再试",
    proTrialUnlockedToast = "已解锁 24 小时 PRO 全部权益！",
    homeCloseAdBtn = "去广告",
    closeAdModalTitle = "免广告 · 解锁全部 PRO",
    closeAdModalDesc = "看 1 条短视频，即可 24 小时免广告并免费体验全部 PRO 皮肤；也可以一次买断，永久享受纯净体验。",
    homeTrialBannerPrefix = "免广告体验中",
    proFreeTrialStatus = "免费试用",
    proLifetimeActiveStatus = "永久有效",
    proOwnedStatusTitle = "您的权益状态",
    proOwnedRestoreHint = "无需再次付费，更换设备可随时恢复购买。",
    proUnlockedBenefit1 = "底部横幅广告已永久移除",
    proUnlockedBenefit1Desc = "界面持续保持纯净无干扰。",
    proUnlockedBenefit2 = "终身 PRO 权益与专属徽章已启用",
    proUnlockedBenefit2Desc = "悬浮时钟与横屏待机纯净畅享。",
    proUnlockedBenefit3 = "全部限定主题皮肤已解锁",
    proUnlockedBenefit3Desc = "支持更换设备随时恢复购买，无续费。"
)

private val ZhTwProSkin = ProSkinStrings(
    skinRacingCrimsonName = "紅黑競速",
    skinRacingCrimsonSub = "陶瓷白框 · 深黑網格 · 競速紅讀秒",
    skinObsidianSub = "經典曜石黑 · 翡翠高精度光效",
    skinPorcelainSub = "極簡晨光白 · 清晰日間讀數",
    skinFollowSystemTitle = "跟隨系統",
    skinFollowSystemSub = "開啟後依系統深淺自動切換你選定的明暗皮膚",
    skinGroupDark = "暗色系皮膚",
    skinGroupLight = "淺色系皮膚",
    skinBasicTag = "基礎",
    skinPreviewTitle = "PRO 皮膚預覽",
    skinPreviewBuyProBtn = "購買 PRO 永久解鎖",
    skinPreviewWatchVideoBtn = "看影片試用 24 小時",
    proModalTitle = "升級 PRO",
    proLifetimeCardTitle = "PRO 永久版",
    proLifetimeBadge = "推薦",
    proOrTryFreeDivider = "或先免費體驗",
    proCurrentTrialDivider = "目前體驗狀態",
    proTrialWatchTitle = "看 1 支影片 · 體驗 24 小時",
    proTrialWatchSub = "暫時隱藏底部橫幅並解鎖全部 PRO 皮膚",
    proTrialActiveStatus = "PRO 體驗剩餘",
    proTrialActiveHint = "到期後自動恢復橫幅 · 隨時可升級永久版",
    proTrialLoadingAd = "影片載入中...",
    proTrialAdUnavailable = "影片暫未就緒，請稍後再試",
    proTrialUnlockedToast = "已解鎖 24 小時 PRO 全部權益！",
    homeCloseAdBtn = "去廣告",
    closeAdModalTitle = "免廣告 · 解鎖全部 PRO",
    closeAdModalDesc = "看 1 支短影片，即可 24 小時免廣告並免費體驗全部 PRO 皮膚；也可以一次買斷，永久享受純淨體驗。",
    homeTrialBannerPrefix = "免廣告體驗中",
    proFreeTrialStatus = "免費試用",
    proLifetimeActiveStatus = "永久有效",
    proOwnedStatusTitle = "您的權益狀態",
    proOwnedRestoreHint = "無需再次付費，更換裝置可隨時恢復購買。",
    proUnlockedBenefit1 = "底部橫幅廣告已永久移除",
    proUnlockedBenefit1Desc = "介面持續保持純淨無干擾。",
    proUnlockedBenefit2 = "終身 PRO 權益與專屬徽章已啟用",
    proUnlockedBenefit2Desc = "懸浮時鐘與橫屏待機純淨暢享。",
    proUnlockedBenefit3 = "全部限定主題皮膚已解鎖",
    proUnlockedBenefit3Desc = "支援更換裝置隨時恢復購買，無續費。"
)

private val JaProSkin = ProSkinStrings(
    skinRacingCrimsonName = "レーシング紅黒",
    skinRacingCrimsonSub = "セラミック白枠 · 深黒グリッド · 紅秒",
    skinObsidianSub = "定番オブシディアン · エメラルド光",
    skinPorcelainSub = "清潔感のあるホワイト基調",
    skinFollowSystemTitle = "システムに合わせる",
    skinFollowSystemSub = "選択したダーク/ライトスキンを自動切替",
    skinGroupDark = "ダークスキン",
    skinGroupLight = "ライトスキン",
    skinBasicTag = "基本",
    skinPreviewTitle = "PRO スキンプレビュー",
    skinPreviewBuyProBtn = "PRO で永久アンロック",
    skinPreviewWatchVideoBtn = "動画を見て 24 時間試用",
    proModalTitle = "PRO にアップグレード",
    proLifetimeCardTitle = "PRO 永久版",
    proLifetimeBadge = "推奨",
    proOrTryFreeDivider = "または無料で体験",
    proCurrentTrialDivider = "現在の体験状況",
    proTrialWatchTitle = "動画 1 本で 24 時間体験",
    proTrialWatchSub = "バナー広告非表示＆PROスキンを24時間開放",
    proTrialActiveStatus = "PRO 体験残り時間",
    proTrialActiveHint = "期限後に広告が戻ります · いつでも永久版へ",
    proTrialLoadingAd = "動画を読み込み中...",
    proTrialAdUnavailable = "動画の準備中です。少ししてからお試しください",
    proTrialUnlockedToast = "24時間の PRO 体験を有効化しました！",
    homeCloseAdBtn = "広告を消す",
    closeAdModalTitle = "24時間 広告なし PRO を体験",
    closeAdModalDesc = "リワード動画を1本視聴すると、24時間バナー広告が消え、すべてのPROスキンが使えます。",
    homeTrialBannerPrefix = "PRO 試用中",
    proFreeTrialStatus = "無料体験",
    proLifetimeActiveStatus = "永久有効",
    proOwnedStatusTitle = "現在の特典ステータス",
    proOwnedRestoreHint = "再購入は不要です。機種変更時はいつでも復元できます。",
    proUnlockedBenefit1 = "バナー広告を永久に非表示中",
    proUnlockedBenefit1Desc = "広告のない快適な画面を維持しています。",
    proUnlockedBenefit2 = "永久 PRO 特典と専用バッジが有効",
    proUnlockedBenefit2Desc = "フローティング時計やスタンバイ中も快適です。",
    proUnlockedBenefit3 = "すべての限定テーマを解放済み",
    proUnlockedBenefit3Desc = "月額課金なし・いつでも復元可能です。"
)

private val KoProSkin = ProSkinStrings(
    skinRacingCrimsonName = "레이싱 크림슨",
    skinRacingCrimsonSub = "세라믹 화이트 베젤 · 크림슨 밀리초",
    skinObsidianSub = "클래식 옵시디언 · 에메랄드 싱크",
    skinPorcelainSub = "깔끔한 포슬린 화이트 테마",
    skinFollowSystemTitle = "시스템 설정 따름",
    skinFollowSystemSub = "선택한 다크/라이트 스킨을 자동 전환",
    skinGroupDark = "다크 스킨",
    skinGroupLight = "라이트 스킨",
    skinBasicTag = "기본",
    skinPreviewTitle = "PRO 스킨 미리보기",
    skinPreviewBuyProBtn = "PRO 평생 잠금 해제",
    skinPreviewWatchVideoBtn = "영상 보고 24시간 체험",
    proModalTitle = "PRO 업그레이드",
    proLifetimeCardTitle = "PRO 평생 소장",
    proLifetimeBadge = "추천",
    proOrTryFreeDivider = "또는 무료로 먼저 체험",
    proCurrentTrialDivider = "현재 체험 상태",
    proTrialWatchTitle = "영상 1개 시청 · 24시간 체험",
    proTrialWatchSub = "배너 광고 숨김 및 모든 PRO 스킨 24시간 개방",
    proTrialActiveStatus = "PRO 체험 남은 시간",
    proTrialActiveHint = "만료 후 배너가 복원됩니다 · 언제든 평생 소장 가능",
    proTrialLoadingAd = "영상 불러오는 중...",
    proTrialAdUnavailable = "영상이 아직 준비되지 않았습니다. 잠시 후 다시 시도하세요",
    proTrialUnlockedToast = "24시간 PRO 체험이 시작되었습니다!",
    homeCloseAdBtn = "광고 끄기",
    closeAdModalTitle = "24시간 광고 없는 PRO 체험",
    closeAdModalDesc = "보상형 광고 1개를 시청하면 24시간 동안 하단 광고가 사라지고 모든 PRO 스킨을 쓸 수 있습니다.",
    homeTrialBannerPrefix = "PRO 체험 중",
    proFreeTrialStatus = "무료 체험",
    proLifetimeActiveStatus = "평생 이용 중",
    proOwnedStatusTitle = "보유 혜택 상태",
    proOwnedRestoreHint = "추가 결제 없이 기기 변경 시 언제든 복원할 수 있습니다.",
    proUnlockedBenefit1 = "배너 광고 영구 제거됨",
    proUnlockedBenefit1Desc = "방해 없는 깔끔한 화면을 유지합니다.",
    proUnlockedBenefit2 = "평생 PRO 혜택 및 전용 배지 활성",
    proUnlockedBenefit2Desc = "플로팅 및 스탠바이 화면을 깔끔하게 이용하세요.",
    proUnlockedBenefit3 = "모든 한정 테마 잠금 해제됨",
    proUnlockedBenefit3Desc = "구독 없이 모든 기기에서 언제든 복원 가능합니다."
)

private val ThProSkin = ProSkinStrings(
    skinRacingCrimsonName = "เรซซิ่งคริมสัน",
    skinRacingCrimsonSub = "กรอบขาวเซรามิก · พื้นดำแดง",
    skinObsidianSub = "ออบซิเดียนคลาสสิก · แสงมรกต",
    skinPorcelainSub = "สีขาวสะอาดตา อ่านง่ายกลางแจ้ง",
    skinFollowSystemTitle = "ตามธีมระบบ",
    skinFollowSystemSub = "สลับสกินมืด/สว่างที่คุณเลือกไว้อัตโนมัติ",
    skinGroupDark = "สกินโทนมืด",
    skinGroupLight = "สกินโทนสว่าง",
    skinBasicTag = "พื้นฐาน",
    skinPreviewTitle = "ตัวอย่างสกิน PRO",
    skinPreviewBuyProBtn = "ปลดล็อกถาวรด้วย PRO",
    skinPreviewWatchVideoBtn = "ดูวิดีโอ · ทดลองใช้ 24 ชม.",
    proModalTitle = "อัปเกรด PRO",
    proLifetimeCardTitle = "PRO ตลอดชีพ",
    proLifetimeBadge = "แนะนำ",
    proOrTryFreeDivider = "หรือทดลองใช้ฟรี",
    proCurrentTrialDivider = "สถานะทดลองใช้",
    proTrialWatchTitle = "ดูวิดีโอ 1 คลิป · ทดลองใช้ 24 ชม.",
    proTrialWatchSub = "ซ่อนโฆษณาแบนเนอร์และใช้สกิน PRO ทั้งหมด 24 ชม.",
    proTrialActiveStatus = "เวลาทดลอง PRO ที่เหลือ",
    proTrialActiveHint = "โฆษณาจะกลับมาเมื่อหมดเวลา · อัปเกรดถาวรได้ตลอด",
    proTrialLoadingAd = "กำลังโหลดวิดีโอ...",
    proTrialAdUnavailable = "วิดีโอยังไม่พร้อม กรุณาลองใหม่ภายหลัง",
    proTrialUnlockedToast = "เปิดใช้งาน PRO ทดลอง 24 ชั่วโมงแล้ว!",
    homeCloseAdBtn = "ปิดโฆษณา",
    closeAdModalTitle = "ทดลอง PRO ไร้โฆษณา 24 ชม.",
    closeAdModalDesc = "รับชมวิดีโอสั้น 1 คลิปเพื่อปิดโฆษณาแบนเนอร์และปลดล็อกสกิน PRO ทุกแบบเป็นเวลา 24 ชั่วโมง",
    homeTrialBannerPrefix = "ทดลอง PRO",
    proFreeTrialStatus = "ทดลองฟรี",
    proLifetimeActiveStatus = "ใช้งานถาวร"
)

private val ViProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Đua Đỏ Đen",
    skinRacingCrimsonSub = "Viền trắng gốm · Lưới đen · Đỏ rực",
    skinObsidianSub = "Đen Obsidian cổ điển · Ánh ngọc",
    skinPorcelainSub = "Trắng sứ tối giản · Dễ nhìn",
    skinFollowSystemTitle = "Theo hệ thống",
    skinFollowSystemSub = "Tự chuyển giữa giao diện tối & sáng đã chọn",
    skinGroupDark = "GIAO DIỆN TỐI",
    skinGroupLight = "GIAO DIỆN SÁNG",
    skinBasicTag = "CƠ BẢN",
    skinPreviewTitle = "Xem trước giao diện PRO",
    skinPreviewBuyProBtn = "Mở khóa vĩnh viễn PRO",
    skinPreviewWatchVideoBtn = "Xem video · Dùng thử 24h",
    proModalTitle = "Nâng cấp PRO",
    proLifetimeCardTitle = "PRO Trọn Đời",
    proLifetimeBadge = "TỐT NHẤT",
    proOrTryFreeDivider = "HOẶC DÙNG THỬ MIỄN PHÍ",
    proCurrentTrialDivider = "TRẠNG THÁI DÙNG THỬ",
    proTrialWatchTitle = "Xem 1 Video · Dùng thử 24 Giờ",
    proTrialWatchSub = "Ẩn quảng cáo biểu ngữ & mở khóa giao diện PRO trong 24h",
    proTrialActiveStatus = "Thời gian PRO còn lại",
    proTrialActiveHint = "Quảng cáo sẽ hiện lại khi hết hạn · Nâng cấp bất cứ lúc nào",
    proTrialLoadingAd = "Đang tải video...",
    proTrialAdUnavailable = "Video chưa sẵn sàng, vui lòng thử lại sau",
    proTrialUnlockedToast = "Đã mở khóa dùng thử PRO 24 giờ!",
    homeCloseAdBtn = "Tắt quảng cáo",
    closeAdModalTitle = "Trải nghiệm PRO 24h không quảng cáo",
    closeAdModalDesc = "Xem 1 video ngắn để ẩn toàn bộ quảng cáo biểu ngữ và dùng thử mọi giao diện PRO trong 24 giờ.",
    homeTrialBannerPrefix = "Dùng thử PRO",
    proFreeTrialStatus = "Dùng thử miễn phí",
    proLifetimeActiveStatus = "VĨNH VIỄN"
)

private val IdProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Bingkai keramik putih · Aksen merah",
    skinObsidianSub = "Obsidian klasik · Sinkron zamrud",
    skinPorcelainSub = "Putih porselen bersih & tajam",
    skinFollowSystemTitle = "Ikuti Sistem",
    skinFollowSystemSub = "Beralih otomatis antara skin gelap & terang pilihan",
    skinGroupDark = "SKIN GELAP",
    skinGroupLight = "SKIN TERANG",
    skinBasicTag = "DASAR",
    skinPreviewTitle = "Pratinjau Skin PRO",
    skinPreviewBuyProBtn = "Buka Permanen PRO",
    skinPreviewWatchVideoBtn = "Tonton Video · Coba 24 Jam",
    proModalTitle = "Upgrade PRO",
    proLifetimeCardTitle = "PRO Seumur Hidup",
    proLifetimeBadge = "HEMAT",
    proOrTryFreeDivider = "ATAU COBA GRATIS",
    proCurrentTrialDivider = "MASA COBA AKTIF",
    proTrialWatchTitle = "Tonton 1 Video · Coba 24 Jam",
    proTrialWatchSub = "Sembunyikan banner iklan & buka skin PRO selama 24 jam",
    proTrialActiveStatus = "Sisa Waktu Coba PRO",
    proTrialActiveHint = "Iklan kembali setelah berakhir · Upgrade kapan saja",
    proTrialLoadingAd = "Memuat video...",
    proTrialAdUnavailable = "Video belum siap, silakan coba lagi sebentar",
    proTrialUnlockedToast = "Uji coba PRO 24 jam aktif!",
    homeCloseAdBtn = "Tutup Iklan",
    closeAdModalTitle = "Nikmati PRO Bebas Iklan 24 Jam",
    closeAdModalDesc = "Tonton 1 video singkat untuk menyembunyikan iklan dan membuka semua skin PRO selama 24 jam.",
    homeTrialBannerPrefix = "Coba PRO",
    proFreeTrialStatus = "Uji Coba Gratis",
    proLifetimeActiveStatus = "AKTIF SELAMANYA"
)

private val MsProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Bingkai seramik putih · Aksen merah",
    skinObsidianSub = "Obsidian klasik · Segerak zamrud",
    skinPorcelainSub = "Porselin putih bersih & jelas",
    skinFollowSystemTitle = "Ikut Sistem",
    skinFollowSystemSub = "Tukar automatik antara kulit gelap & cerah pilihan",
    skinGroupDark = "KULIT GELAP",
    skinGroupLight = "KULIT CERAH",
    skinBasicTag = "ASAS",
    skinPreviewTitle = "Pratonton Kulit PRO",
    skinPreviewBuyProBtn = "Buka PRO Kekal",
    skinPreviewWatchVideoBtn = "Tonton Video · Cuba 24 Jam",
    proModalTitle = "Naik Taraf PRO",
    proLifetimeCardTitle = "PRO Seumur Hidup",
    proLifetimeBadge = "TERBAIK",
    proOrTryFreeDivider = "ATAU CUBA PERCUMA",
    proCurrentTrialDivider = "PERCUBAAN AKTIF",
    proTrialWatchTitle = "Tonton 1 Video · Cuba 24 Jam",
    proTrialWatchSub = "Sembunyikan iklan sepanduk & buka kulit PRO selama 24 jam",
    proTrialActiveStatus = "Baki Masa Percubaan PRO",
    proTrialActiveHint = "Iklan kembali selepas tamat · Naik taraf bila-bila masa",
    proTrialLoadingAd = "Memuatkan video...",
    proTrialAdUnavailable = "Video belum bersedia, sila cuba sebentar lagi",
    proTrialUnlockedToast = "Percubaan PRO 24 jam diaktifkan!",
    homeCloseAdBtn = "Tutup Iklan",
    closeAdModalTitle = "Nikmati PRO Tanpa Iklan 24 Jam",
    closeAdModalDesc = "Tonton 1 video pendek untuk menyembunyikan iklan sepanduk dan membuka semua kulit PRO selama 24 jam.",
    homeTrialBannerPrefix = "Cuba PRO",
    proFreeTrialStatus = "Cuba Percuma",
    proLifetimeActiveStatus = "AKTIF SELAMANYA"
)

private val EsProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Bisel blanco cerámico · Detalles carmesí",
    skinObsidianSub = "Obsidiana clásica · Pulso esmeralda",
    skinPorcelainSub = "Porcelana blanca limpia",
    skinFollowSystemTitle = "Seguir sistema",
    skinFollowSystemSub = "Alternar entre tu skin oscuro y claro elegidos",
    skinGroupDark = "SKINS OSCUROS",
    skinGroupLight = "SKINS CLAROS",
    skinBasicTag = "BÁSICO",
    skinPreviewTitle = "Vista previa Skin PRO",
    skinPreviewBuyProBtn = "Desbloquear PRO para siempre",
    skinPreviewWatchVideoBtn = "Ver video · Probar 24h",
    proModalTitle = "Mejorar a PRO",
    proLifetimeCardTitle = "PRO Permanente",
    proLifetimeBadge = "MEJOR",
    proOrTryFreeDivider = "O PRUEBA GRATIS",
    proCurrentTrialDivider = "PRUEBA ACTIVA",
    proTrialWatchTitle = "Ver 1 video · Probar 24 horas",
    proTrialWatchSub = "Oculta anuncios y desbloquea skins PRO por 24h",
    proTrialActiveStatus = "Prueba PRO restante",
    proTrialActiveHint = "Los anuncios vuelven al expirar · Mejora cuando quieras",
    proTrialLoadingAd = "Cargando video...",
    proTrialAdUnavailable = "Video no disponible aún, inténtalo de nuevo",
    proTrialUnlockedToast = "¡Prueba PRO de 24 horas activada!",
    homeCloseAdBtn = "Quitar anuncios",
    closeAdModalTitle = "Disfruta PRO sin anuncios 24h",
    closeAdModalDesc = "Mira 1 video corto para ocultar los anuncios y probar todos los skins PRO durante 24 horas.",
    homeTrialBannerPrefix = "Prueba PRO",
    proFreeTrialStatus = "Prueba gratis",
    proLifetimeActiveStatus = "ACTIVO DE POR VIDA"
)

private val DeProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Keramikweißer Rahmen · Karmesinrot",
    skinObsidianSub = "Klassisches Obsidian · Smaragd",
    skinPorcelainSub = "Klares Porzellanweiß",
    skinFollowSystemTitle = "System folgen",
    skinFollowSystemSub = "Automatisch zwischen gewähltem Hell/Dunkel wechseln",
    skinGroupDark = "DUNKLE SKINS",
    skinGroupLight = "HELLE SKINS",
    skinBasicTag = "BASIS",
    skinPreviewTitle = "PRO-Skin-Vorschau",
    skinPreviewBuyProBtn = "Mit PRO dauerhaft freischalten",
    skinPreviewWatchVideoBtn = "Video ansehen · 24h testen",
    proModalTitle = "Auf PRO upgraden",
    proLifetimeCardTitle = "PRO Dauerhaft",
    proLifetimeBadge = "TIPP",
    proOrTryFreeDivider = "ODER KOSTENLOS TESTEN",
    proCurrentTrialDivider = "TESTPHASE AKTIV",
    proTrialWatchTitle = "1 Video ansehen · 24 Std. testen",
    proTrialWatchSub = "Banner ausblenden & alle PRO-Skins 24h nutzen",
    proTrialActiveStatus = "Verbleibende PRO-Testzeit",
    proTrialActiveHint = "Danach erscheinen wieder Banner · Jederzeit upgraden",
    proTrialLoadingAd = "Video wird geladen...",
    proTrialAdUnavailable = "Video noch nicht bereit, bitte gleich erneut versuchen",
    proTrialUnlockedToast = "24-Stunden-PRO-Test aktiviert!",
    homeCloseAdBtn = "Werbung weg",
    closeAdModalTitle = "24h werbefreies PRO testen",
    closeAdModalDesc = "Sieh dir 1 kurzes Video an, um alle Banner auszublenden und alle PRO-Skins 24 Stunden lang zu testen.",
    homeTrialBannerPrefix = "PRO-Test",
    proFreeTrialStatus = "Gratis testen",
    proLifetimeActiveStatus = "LEBENSLANG AKTIV"
)

private val FrProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Cadre blanc céramique · Rouge racing",
    skinObsidianSub = "Obsidienne classique · Émeraude",
    skinPorcelainSub = "Porcelaine blanche épurée",
    skinFollowSystemTitle = "Suivre le système",
    skinFollowSystemSub = "Alterner entre vos thèmes sombre et clair choisis",
    skinGroupDark = "THÈMES SOMBRES",
    skinGroupLight = "THÈMES CLAIRS",
    skinBasicTag = "BASE",
    skinPreviewTitle = "Aperçu du thème PRO",
    skinPreviewBuyProBtn = "Débloquer PRO à vie",
    skinPreviewWatchVideoBtn = "Voir une vidéo · Essai 24h",
    proModalTitle = "Passer à PRO",
    proLifetimeCardTitle = "PRO À Vie",
    proLifetimeBadge = "TOP",
    proOrTryFreeDivider = "OU ESSAYER GRATUITEMENT",
    proCurrentTrialDivider = "ESSAI EN COURS",
    proTrialWatchTitle = "1 vidéo · Essai 24 heures",
    proTrialWatchSub = "Masque les bannières et débloque les thèmes PRO 24h",
    proTrialActiveStatus = "Temps d'essai PRO restant",
    proTrialActiveHint = "Les pubs reviennent à la fin · Passez à vie à tout moment",
    proTrialLoadingAd = "Chargement de la vidéo...",
    proTrialAdUnavailable = "Vidéo indisponible, réessayez dans un instant",
    proTrialUnlockedToast = "Essai PRO 24h activé !",
    homeCloseAdBtn = "Sans pub",
    closeAdModalTitle = "Profitez de PRO sans pub 24h",
    closeAdModalDesc = "Regardez 1 courte vidéo pour masquer les bannières et débloquer tous les thèmes PRO pendant 24h.",
    homeTrialBannerPrefix = "Essai PRO",
    proFreeTrialStatus = "Essai gratuit",
    proLifetimeActiveStatus = "ACTIF À VIE"
)

private val PtProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Borda branca cerâmica · Detalhes carmesim",
    skinObsidianSub = "Obsidiana clássica · Pulso esmeralda",
    skinPorcelainSub = "Porcelana branca limpa",
    skinFollowSystemTitle = "Seguir sistema",
    skinFollowSystemSub = "Alternar entre suas skins escura e clara escolhidas",
    skinGroupDark = "SKINS ESCURAS",
    skinGroupLight = "SKINS CLARAS",
    skinBasicTag = "BÁSICO",
    skinPreviewTitle = "Prévia da Skin PRO",
    skinPreviewBuyProBtn = "Desbloquear PRO Vitalício",
    skinPreviewWatchVideoBtn = "Ver vídeo · Testar 24h",
    proModalTitle = "Atualizar para PRO",
    proLifetimeCardTitle = "PRO Vitalício",
    proLifetimeBadge = "MELHOR",
    proOrTryFreeDivider = "OU TESTE GRÁTIS",
    proCurrentTrialDivider = "TESTE ATIVO",
    proTrialWatchTitle = "Ver 1 vídeo · Testar 24 horas",
    proTrialWatchSub = "Oculta anúncios e libera todas as skins PRO por 24h",
    proTrialActiveStatus = "Tempo restante do teste PRO",
    proTrialActiveHint = "Os anúncios voltam ao expirar · Atualize quando quiser",
    proTrialLoadingAd = "Carregando vídeo...",
    proTrialAdUnavailable = "Vídeo indisponível no momento, tente novamente",
    proTrialUnlockedToast = "Teste PRO de 24 horas ativado!",
    homeCloseAdBtn = "Remover anúncios",
    closeAdModalTitle = "Curta o PRO sem anúncios por 24h",
    closeAdModalDesc = "Assista a 1 vídeo curto para ocultar os banners e desbloquear todas as skins PRO por 24 horas.",
    homeTrialBannerPrefix = "Teste PRO",
    proFreeTrialStatus = "Teste grátis",
    proLifetimeActiveStatus = "ATIVO VITALÍCIO"
)

private val ItProSkin = ProSkinStrings(
    skinRacingCrimsonName = "Racing Crimson",
    skinRacingCrimsonSub = "Cornice bianca ceramica · Rosso racing",
    skinObsidianSub = "Ossidiana classica · Smeraldo",
    skinPorcelainSub = "Porcellana bianca essenziale",
    skinFollowSystemTitle = "Segui sistema",
    skinFollowSystemSub = "Alterna tra le skin scura e chiara selezionate",
    skinGroupDark = "SKIN SCURE",
    skinGroupLight = "SKIN CHIARE",
    skinBasicTag = "BASE",
    skinPreviewTitle = "Anteprima Skin PRO",
    skinPreviewBuyProBtn = "Sblocca PRO a vita",
    skinPreviewWatchVideoBtn = "Guarda video · Prova 24h",
    proModalTitle = "Passa a PRO",
    proLifetimeCardTitle = "PRO A Vita",
    proLifetimeBadge = "TOP",
    proOrTryFreeDivider = "OPPURE PROVA GRATIS",
    proCurrentTrialDivider = "PROVA ATTIVA",
    proTrialWatchTitle = "Guarda 1 video · Prova 24 ore",
    proTrialWatchSub = "Nasconde i banner e sblocca tutte le skin PRO per 24h",
    proTrialActiveStatus = "Tempo residuo prova PRO",
    proTrialActiveHint = "I banner tornano alla scadenza · Passa a vita quando vuoi",
    proTrialLoadingAd = "Caricamento video...",
    proTrialAdUnavailable = "Video non pronto, riprova tra poco",
    proTrialUnlockedToast = "Prova PRO di 24 ore attivata!",
    homeCloseAdBtn = "Togli pubblicità",
    closeAdModalTitle = "Prova PRO senza pubblicità 24h",
    closeAdModalDesc = "Guarda 1 breve video per nascondere i banner e sbloccare tutte le skin PRO per 24 ore.",
    homeTrialBannerPrefix = "Prova PRO",
    proFreeTrialStatus = "Prova gratis",
    proLifetimeActiveStatus = "ATTIVO A VITA"
)

fun getProSkinStrings(languageCode: String): ProSkinStrings {
    return when (languageCode) {
        "zh-CN" -> ZhCnProSkin
        "zh-TW" -> ZhTwProSkin
        "ja" -> JaProSkin
        "ko" -> KoProSkin
        "th" -> ThProSkin
        "vi" -> ViProSkin
        "id" -> IdProSkin
        "ms" -> MsProSkin
        "es" -> EsProSkin
        "de" -> DeProSkin
        "fr" -> FrProSkin
        "pt" -> PtProSkin
        "it" -> ItProSkin
        else -> EnProSkin
    }
}
