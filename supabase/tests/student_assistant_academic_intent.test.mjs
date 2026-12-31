import assert from "node:assert/strict";
import test from "node:test";
import { academicRelation, tuitionPaymentFollowUp } from "../functions/student-assistant/academic-intent.ts";
import { answerRegulationQuestion, groundedRegulationFallback } from "../functions/student-assistant/documents.ts";

const now=()=>Date.parse("2026-12-31T10:00:00Z");
const lock={id:"uth-aca-011",procedure:"TUITION_AND_SCHOLARSHIP",title:"Quyết định 750",url:"https://daotao.ut.edu.vn/qd750.pdf",
  section:"Điều 14 khoản 3",excerpt:"Sinh viên chưa hoàn thành việc đóng học phí trong học kỳ sẽ bị tạm ngừng đăng ký học phần của học kỳ kế tiếp;",
  version:"750/QĐ-ĐHGTVT (2021)",verifiedAt:"2026-12-17T00:00:00Z",reviewStatus:"APPROVED",audience:"PUBLIC_STUDENTS",sourceSha256:"a".repeat(64),
  cohortScope:"K2021_K2025",coveredFacets:["ELIGIBILITY"]};
const unlock={...lock,id:"uth-aca-011-b",section:"Điều 14 khoản 3 ý 2",excerpt:"sau khi hoàn thành việc đóng học phí sinh viên sẽ được hủy bỏ việc tạm ngừng đăng ký học phần để thực hiện đăng ký học phần và phải chịu hoàn toàn trách nhiệm về các vấn đề phát sinh trong việc đăng ký học phần và khối lượng học tập."};
const context={anchorQuery:"K2023 chưa đóng học phí có được đăng ký học phần không?",cohortScope:"K2021_K2025",procedure:"TUITION_AND_SCHOLARSHIP",citationIds:[lock.id,unlock.id]};

test("short payment state is explicit and unrelated searches are not continuations",()=>{
  for (const q of ["còn nợ","chưa đóng","chưa nộp hp","không đóng học phí"]) assert.equal(tuitionPaymentFollowUp(q),"DEBT");
  for (const q of ["đóng rồi thì sao","đóng học phí rồi thì sao","đã đóng","nộp đủ rồi"]) assert.equal(tuitionPaymentFollowUp(q),"PAID");
  for (const q of ["đừng tìm ví","đóng rồi hỏi sự kiện","còn nợ tiền phòng trọ","đăng ký sự kiện","đóng bao nhiêu tiền học"]) assert.equal(tuitionPaymentFollowUp(q),null);
  assert.equal(academicRelation(context.anchorQuery),"TUITION_REGISTRATION");
});

test("scoped payment follow-up verifies release rule rather than treating original unpaid state as current",async()=>{
  const queries=[];
  const result=await answerRegulationQuestion("đóng rồi thì sao",{query:async q=>{queries.push(q);return [lock,unlock]}},
    now,new AbortController().signal,context);
  assert.equal(result.status,"EXACT_MATCH",JSON.stringify(result));
  assert.ok(result.contextSeed.usedAnchorFallback);
  assert.deepEqual(result.citations.map(c=>c.id),[lock.id,unlock.id]);
  assert.match(queries[0],/dong hoc phi.*dang ky hoc phan/);
  assert.match(groundedRegulationFallback("đóng rồi thì sao",result.citations,"vi"),/sau khi hoàn thành nghĩa vụ học phí.*hủy bỏ/);
  const missingUnlock=await answerRegulationQuestion("đóng rồi thì sao",{query:async()=>[lock]},now,new AbortController().signal,context);
  assert.equal(missingUnlock.status,"INSUFFICIENT_EVIDENCE");
  const unspecified=await answerRegulationQuestion("đóng rồi thì sao",{query:async()=>[lock,unlock]},now,new AbortController().signal,{...context,cohortScope:"ALL_ACTIVE"});
  assert.equal(unspecified.status,"INSUFFICIENT_EVIDENCE");
});
