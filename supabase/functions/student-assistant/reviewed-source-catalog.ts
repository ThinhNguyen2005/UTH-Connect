// Immutable approved public evidence bindings and complete policy units.
// Keep data separate from intent/retrieval/answer orchestration.
interface LegacyEvidenceUnit {
  ids: readonly string[];
}
// The catalog is data, not a set of question/answer examples. Each verified
// passage is bound once to its exact source, locator and UTF-8 excerpt hash;
// the claim units refer to those immutable passage IDs.
export const LEGACY_SOURCE_REVISIONS = {
  "legacy": {
    "url": "https://daotao.ut.edu.vn/userfiles/files/Quy%20che/Quy%20dinh%20cua%20Truong/2021-Quyet%20dinh%20ban%20hanh%20Quy%20che%20dao%20tao%20tin%20chi%20theo%20thong%20thu%2008.pdf",
    "sha": "7a94dbd015bdba1298493f480194d42f7dca37b18b0781b3a0f3480026efac05",
    "version": "750/QĐ-ĐHGTVT (2021)"
  },
  "amendment": {
    "url": "https://daotao.ut.edu.vn/wp-content/uploads/2024/10/382-QD_DHGTVT_0002.pdf",
    "sha": "40c0f7c32cd67438ea0ea0031000a5e7fff002c3f8d09cf87acc33f42c862978",
    "version": "382/QĐ-ĐHGTVT (2023)"
  }
} as const;
type LegacyRevision = keyof typeof LEGACY_SOURCE_REVISIONS;
export const LEGACY_PASSAGE_BINDINGS: Readonly<Record<string,{revision:LegacyRevision;section:string;sha:string}>> = {
  "uth-aca-004": {
    "revision": "legacy",
    "section": "Điều 4, khoản 3, điểm c; tr. 4",
    "sha": "6f569595a38659bce561e20744fbfbf84090f8424f1690d6239c6fc5fed95813"
  },
  "uth-aca-004-b": {
    "revision": "legacy",
    "section": "Điều 4, khoản 3, điểm d; tr. 4",
    "sha": "0e3215a651dbbfbdda867acacb03d1ce0e304fcc9bac06afdf106d06712b0a2a"
  },
  "uth-aca-004-c": {
    "revision": "legacy",
    "section": "Điều 4, khoản 3, điểm đ; tr. 5",
    "sha": "2e08991562a97797eb158877747964c55b03e21415b5bf30c08eed53df44431e"
  },
  "uth-aca-005": {
    "revision": "amendment",
    "section": "Điều 9, khoản 1 (ý 1 - đăng ký trực tuyến); tr. 2",
    "sha": "c167f5781869240983f624655f251128fd587ff82c8c639346dcd8a51f3db337"
  },
  "uth-aca-005-b": {
    "revision": "amendment",
    "section": "Điều 9, khoản 1 (ý 2 - học kỳ chính đầu tiên); tr. 2",
    "sha": "538031e5064ae48d229348f79b0dbd89c6a3eeaf047346bfe760e088e3895396"
  },
  "uth-aca-005-c": {
    "revision": "amendment",
    "section": "Điều 9, khoản 2 (ý 1 - điều kiện học phần); tr. 2",
    "sha": "3a5c9222f21b63d059a2ad9cadbd5ede568ff9bc1ed682f9ab0e00b1d98658b5"
  },
  "uth-aca-005-d": {
    "revision": "amendment",
    "section": "Điều 9, khoản 2 (ý 2 - đối tượng tiếng Anh); tr. 2",
    "sha": "80e40f956bc1295b6dc7a04c07ad8b8022adff9e53f748a3710b8188567dac4e"
  },
  "uth-aca-005-e": {
    "revision": "amendment",
    "section": "Điều 9, khoản 2 (ý 3 - tiến độ tiếng Anh); tr. 2",
    "sha": "7d39574986fafd38f5c1c41335f2089e1cc78784b13ad170ae631daf2de1267d"
  },
  "uth-aca-006": {
    "revision": "legacy",
    "section": "Điều 9, khoản 4 (ý 1 - tối đa 20 tín chỉ); tr. 8",
    "sha": "54fd1f1414f5844575ca0df1d136723ce98cc7ab70b40906731ca47815cb6180"
  },
  "uth-aca-006-b": {
    "revision": "legacy",
    "section": "Điều 9, khoản 4 (ý 2 - học yếu, cảnh báo 14 tín chỉ); tr. 8–9",
    "sha": "8b56af70cd791d609466b9ee1bde45f4c839f82925827257283b9746136cea57"
  },
  "uth-aca-006-c": {
    "revision": "legacy",
    "section": "Điều 9, khoản 3 (ý 1 - tối thiểu 12 tín chỉ); tr. 8",
    "sha": "13b69f4e44e848ac5d5070e2b243b4f1783dbdac44ca94876b05404fa0abcaf3"
  },
  "uth-aca-006-d": {
    "revision": "legacy",
    "section": "Điều 9, khoản 3 (ý 2 - tham chiếu kế hoạch chuẩn); tr. 8",
    "sha": "563db67821475da61274a7f311173040f7b8a2d4681a7b936a1706eeda8b92ea"
  },
  "uth-aca-007": {
    "revision": "legacy",
    "section": "Điều 10, khoản 1 (quy tắc chung học lại); tr. 9",
    "sha": "59142f2a7722d437967180a72f86232ac7f32545f94dafc4fe8b65ff4c8e803b"
  },
  "uth-aca-007-b": {
    "revision": "legacy",
    "section": "Điều 10, khoản 3; tr. 9",
    "sha": "5cfefca544472ec956dbb974f5a2f59e876dd4ce1323828e2faac7a14d0eeda1"
  },
  "uth-aca-007-c": {
    "revision": "legacy",
    "section": "Điều 10, khoản 5; tr. 10",
    "sha": "f1cef77254056e47439c5a44630ef61adb9d193ed37aac5dcd2be6ea6f821dde"
  },
  "uth-aca-007-d": {
    "revision": "legacy",
    "section": "Điều 10, khoản 1, điểm b; tr. 9",
    "sha": "28c85270200ff5fe3acc2c2128ca31486dea4fb74beb8fb371aed4124918c1b4"
  },
  "uth-aca-007-e": {
    "revision": "legacy",
    "section": "Điều 10, khoản 1, điểm a; tr. 9",
    "sha": "def1dab357267c6e12970e85c41209d2db44174e7bb1b80f5396b8979830c3d8"
  },
  "uth-aca-008": {
    "revision": "legacy",
    "section": "Điều 13, khoản 2 (làm tròn điểm học phần); tr. 11",
    "sha": "6ef6c65e60f03a2730b60aed576231d380047e0e03251a6ccb8402c98d2409b7"
  },
  "uth-aca-008-b": {
    "revision": "legacy",
    "section": "Điều 13, khoản 2, điểm a; tr. 11",
    "sha": "3cbd6f5fe98cd838ece70dc6997ca0e509f39cc9cbbcd2c2495af1e742dfa578"
  },
  "uth-aca-008-c": {
    "revision": "legacy",
    "section": "Điều 13, khoản 2, điểm b; tr. 11",
    "sha": "141f02589d5c45c3844525c5dc65a891f6b04d64cd65af69782879c107f3a15b"
  },
  "uth-aca-009": {
    "revision": "amendment",
    "section": "Điều 12, khoản 3 (ý 1 - giới hạn 50% trực tuyến); tr. 3",
    "sha": "6915d6197322481c79656df8da2536c2bb66ca636db41ad2dd5bee63da6a6e40"
  },
  "uth-aca-009-b": {
    "revision": "amendment",
    "section": "Điều 12, khoản 3 (ý 2 - ngoại lệ đồ án, khóa luận); tr. 3",
    "sha": "61f189356bf27f0fbfed56dbd3fc213bfdab6686bb4f491856c042243f0ae3c2"
  },
  "uth-aca-009-c": {
    "revision": "amendment",
    "section": "Điều 12, khoản 3, điểm a–c; tr. 3",
    "sha": "eb9a34a5a2e5f3de6ecabdd698cfbc4a43ebba23bc17ae7538ec9a38572fb6fb"
  },
  "uth-aca-009-d": {
    "revision": "amendment",
    "section": "Điều 12, khoản 2, điểm b; tr. 3",
    "sha": "ca4745d8aa8b9a892d82095ad82a41fec8f9fadeccc8286460a30fb2e6afb969"
  },
  "uth-aca-009-e": {
    "revision": "amendment",
    "section": "Điều 12, khoản 4, điểm d; tr. 3",
    "sha": "6e8c9386ba5d3f7b8a5f3ce3101f8fd96addc0020bb54e889631f5025076dbe5"
  },
  "uth-draft-20261229-absent-assessment": {
    "revision": "amendment",
    "section": "Điều 12, khoản 4a, tr.3",
    "sha": "ea131ed96bf2eb4a1822d2229dc0a75f75ea4d96213143eb2b50a0ace2587241"
  },
  "uth-draft-20261229-appeal-reviewer": {
    "revision": "amendment",
    "section": "Điều 12, khoản 9d, tr.4",
    "sha": "ae3d44648a9cca5e7dc1a2dc80c2ff6a56cbac0e5c1ad21c8eb0002cca0db398"
  },
  "uth-draft-20261229-appeal-types": {
    "revision": "amendment",
    "section": "Điều 12, khoản 9a, tr.4",
    "sha": "7c445804b96e5048a6bbd92fb7db3d215beb55729088d59b6a3473f6fd63a998"
  },
  "uth-draft-20261229-component-count": {
    "revision": "amendment",
    "section": "Điều 12, khoản 2, tr.3",
    "sha": "d6c2eb75d75c9918891e65111d1f0508ed5b237138059e3b79c30e6ad0b134eb"
  },
  "uth-draft-20261229-lab-grade": {
    "revision": "amendment",
    "section": "Điều 12, khoản 5, tr.4",
    "sha": "76d78abe0dff58ae28a2b55b9765cd79b43965c34c264211e1fdc4b233ff13ab"
  },
  "uth-draft-20261229-reassessment-limit": {
    "revision": "amendment",
    "section": "Điều 12, khoản 4b, tr.3",
    "sha": "618a5439a0ed257ffcb03d0b15666ec0eebcaaa16584cf6abbb90c3127401f0e"
  },
  "uth-draft-20261229-reassessment-time": {
    "revision": "amendment",
    "section": "Điều 12, khoản 4c, tr.3",
    "sha": "c8ec8d0347b2d0b78d46063026bd75dbc8412baed1e18acfc943aab18409417a"
  }
};
export const LEGACY_POLICY_UNITS: Readonly<Record<string,LegacyEvidenceUnit>> = {
  "warningCreditCap": {
    "ids": [
      "uth-aca-006-b",
      "uth-aca-006"
    ]
  },
  "appealReview": {
    "ids": [
      "uth-draft-20261229-appeal-types",
      "uth-draft-20261229-appeal-reviewer"
    ]
  },
  "thesisOnlineAssessment": {
    "ids": [
      "uth-aca-009",
      "uth-aca-009-b",
      "uth-aca-009-c"
    ]
  },
  "assessmentZero": {
    "ids": [
      "uth-aca-009-e"
    ]
  },
  "registrationOverview": {
    "ids": ["uth-aca-005","uth-aca-005-b","uth-aca-005-c"]
  },
  "registrationPortal": {
    "ids": [
      "uth-aca-005"
    ]
  },
  "firstSemesterRegistration": {
    "ids": [
      "uth-aca-005-b"
    ]
  },
  "registrationRequirements": {
    "ids": [
      "uth-aca-005-c"
    ]
  },
  "registrationEnglish": {
    "ids": [
      "uth-aca-005-c",
      "uth-aca-005-d",
      "uth-aca-005-e"
    ]
  },
  "prerequisiteDefinitions": {
    "ids": [
      "uth-aca-004",
      "uth-aca-004-b",
      "uth-aca-004-c"
    ]
  },
  "minimumCredits": {
    "ids": [
      "uth-aca-006-c",
      "uth-aca-006-d"
    ]
  },
  "gradeScale": {
    "ids": [
      "uth-aca-008",
      "uth-aca-008-b",
      "uth-aca-008-c"
    ]
  },
  "retakeGeneral": {
    "ids": [
      "uth-aca-007",
      "uth-aca-007-e",
      "uth-aca-007-d"
    ]
  },
  "retakeRequired": {
    "ids": [
      "uth-aca-007",
      "uth-aca-007-e"
    ]
  },
  "retakeElective": {
    "ids": [
      "uth-aca-007",
      "uth-aca-007-d"
    ]
  },
  "retakeImprove": {
    "ids": [
      "uth-aca-007-b",
      "uth-aca-007-c"
    ]
  },
  "assessmentAbsence": {
    "ids": [
      "uth-draft-20261229-absent-assessment"
    ]
  },
  "assessmentAbsentZero": {
    "ids": [
      "uth-draft-20261229-absent-assessment",
      "uth-aca-009-e"
    ]
  },
  "reassessment": {
    "ids": [
      "uth-draft-20261229-reassessment-limit",
      "uth-draft-20261229-reassessment-time"
    ]
  },
  "assessmentWeights": {
    "ids": [
      "uth-aca-009-d"
    ]
  },
  "labAssessment": {
    "ids": [
      "uth-draft-20261229-lab-grade"
    ]
  },
  "assessmentComponents": {
    "ids": [
      "uth-draft-20261229-component-count"
    ]
  }
};
