package com.back.global.initData;

import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

// ─────────────────────────────────────────────────────────────────────────────
// [작동 순서 요약]
//
//  앱 시작
//    │
//    ├─ (1) work1() ─ DB에 게시글이 없으면 샘플 게시글 2개 생성 (트랜잭션)
//    │
//    ├─ (2) work2() ─ ID=1인 게시글을 읽어서 콘솔에 출력 (읽기 전용 트랜잭션)
//    │
//    └─ (3) work3() ─ 별도 스레드에서 실행됨
//                      ID=1 게시글 수정 시도 → 강제로 예외 발생 → 트랜잭션 롤백
//                      (즉, 수정이 취소되어 DB에 반영되지 않음)
// ─────────────────────────────────────────────────────────────────────────────

// @Configuration : "이 클래스는 앱의 설정(환경 구성)을 담당한다"고 Spring에게 알려주는 표시.
//                  Spring은 앱 시작 시 이 클래스를 특별히 읽어 처리한다.
@Configuration

// @RequiredArgsConstructor : Lombok 라이브러리가 제공하는 편의 기능.
//                            'final'로 선언된 필드를 매개변수로 받는 생성자를
//                            자동으로 만들어 준다. (아래 postService가 해당)
//                            → 직접 생성자 코드를 쓰지 않아도 된다.
@RequiredArgsConstructor
public class BaseInitData {

    // @Autowired : Spring에게 "이 변수에 알맞은 객체를 자동으로 넣어달라"고 요청하는 표시.
    //              개발자가 직접 new BaseInitData() 같은 코드를 쓰지 않아도 된다.
    @Autowired

    // @Lazy : "이 객체는 당장 만들지 말고, 실제로 쓸 때 만들어라"는 지시.
    //         ★ 핵심 이유 ★
    //         self는 이 클래스 자기 자신을 가리키는데, 앱 시작 직후에는
    //         아직 이 클래스 자체가 완전히 준비되지 않아 서로 먼저 만들어야 하는
    //         '닭이 먼저냐 달걀이 먼저냐' 문제가 생긴다.
    //         @Lazy를 붙이면 실제로 self를 사용하는 순간까지 생성을 미뤄서 이 문제를 해결한다.
    @Lazy
    private BaseInitData self;
    // ↑ self를 따로 쓰는 이유:
    //   @Transactional은 Spring이 중간에서 '대리인(프록시)'을 만들어 DB 트랜잭션을 관리한다.
    //   그런데 같은 클래스 안에서 this.work1() 처럼 직접 호출하면 대리인을 거치지 않아서
    //   @Transactional이 작동하지 않는다.
    //   self는 Spring이 만든 '대리인 버전의 나 자신'이므로, self.work1() 처럼 호출하면
    //   @Transactional이 정상적으로 작동한다.

    // final : 한 번 값이 정해지면 바꿀 수 없다는 표시.
    //         @RequiredArgsConstructor가 이 필드를 생성자로 자동 주입해 준다.
    // PostService : 게시글(Post)과 관련된 비즈니스 로직(저장, 조회, 수정 등)을 모아놓은 클래스.
    private final PostService postService;

    // ─────────────────────────────────────────────────────────────────────────
    // @Bean : Spring에게 "이 메서드가 반환하는 객체를 Spring이 관리하는 부품으로 등록해라"는 표시.
    // ApplicationRunner : 앱이 완전히 시작된 직후 딱 한 번 실행되는 특별한 객체.
    //                     main() 다음에 가장 먼저 실행되는 시작 코드를 작성할 때 사용한다.
    // ─────────────────────────────────────────────────────────────────────────
    @Bean
    ApplicationRunner baseInitDataApplicationRunner() {

        // args -> { ... } : 람다식(Lambda). 메서드를 짧게 표현하는 방법.
        //                   "앱이 시작되면 이 중괄호 안의 코드를 실행해라"는 의미.
        return args -> {

            // [실행 순서 1] work1 호출 → 완전히 끝날 때까지 기다림
            self.work1();

            // [실행 순서 2] work2 호출 → 완전히 끝날 때까지 기다림
            self.work2();

            // [실행 순서 3] work3는 별도 '스레드'에서 실행됨
            // new Thread(...) : 새로운 실행 흐름(스레드)을 만든다.
            //                   스레드란 프로그램 안에서 동시에 돌아가는 독립적인 작업 단위.
            //                   마치 TV를 보면서 동시에 음악을 듣는 것처럼,
            //                   메인 흐름과 별도로 work3가 독립적으로 실행된다.
            // .start()        : 새로 만든 스레드를 실제로 시작한다.
            //                   이 줄 이후 메인 흐름은 work3의 완료를 기다리지 않는다.
            new Thread(()
                    -> self.work3()).start();
        };
    }

    // ─────────────────────────────────────────────────────────────────────────
    // @Transactional : DB 작업을 하나의 '묶음'으로 처리한다.
    //                  이 메서드 안의 모든 DB 작업이 전부 성공하면 한꺼번에 저장(커밋),
    //                  중간에 하나라도 실패(예외)하면 전부 없던 일로 되돌린다(롤백).
    //                  은행 이체에 비유하면: 내 계좌 출금 + 상대 계좌 입금이 둘 다 성공해야
    //                  최종 반영되고, 하나라도 실패하면 둘 다 취소되는 것과 같다.
    // ─────────────────────────────────────────────────────────────────────────
    @Transactional
    void work1() {

        // postService.count() : 현재 DB에 저장된 게시글 수를 가져온다.
        // > 0                 : "0보다 크다" → 즉 게시글이 이미 1개 이상 있다는 뜻.
        // return              : 조건이 참이면 메서드를 즉시 종료한다.
        // ★ 의도 ★ : 앱을 재시작해도 이미 데이터가 있으면 중복 생성하지 않도록 방어하는 코드.
        if (postService.count() > 0) return;

        // postService.write("제목", "내용") : 게시글을 DB에 저장하고 저장된 Post 객체를 반환.
        // Post post1 = ...                  : 반환된 결과를 post1 변수에 담는다.
        Post post1 = postService.write("제목1", "내용1");
        Post post2 = postService.write("제목2", "내용2");

        // post1.getId() : 방금 저장된 게시글에 DB가 자동으로 부여한 고유 번호(ID)를 가져온다.
        // System.out.println(...) : 콘솔(터미널)에 값을 출력한다.
        System.out.println(post1.getId());
        System.out.println(post2.getId());

        System.out.println("기본 데이터가 초기화되었습니다.");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // @Transactional(readOnly = true) : 읽기 전용 트랜잭션.
    //                                   DB에서 데이터를 읽기만 하고 수정은 하지 않을 때 사용.
    //                                   성능 최적화 효과가 있고, 실수로 데이터를 변경하는 것을 방지한다.
    // ─────────────────────────────────────────────────────────────────────────
    @Transactional(readOnly = true)
    void work2() {

        // Optional<Post> : "Post 객체가 있을 수도 있고 없을 수도 있다"를 표현하는 포장 상자.
        //                  DB에서 찾지 못했을 때 null 대신 "빈 Optional"을 반환해서
        //                  NullPointerException(값이 없는데 사용했을 때 생기는 오류)을 예방한다.
        // postService.findById(1) : ID가 1인 게시글을 DB에서 찾아서 Optional로 감싸 반환.
        Optional<Post> opPost1 = postService.findById(1);

        // opPost1.get() : Optional 포장 상자를 열어서 안에 있는 실제 Post 객체를 꺼낸다.
        //                 ⚠ 주의: 상자가 비어있을 때(게시글이 없을 때) get()을 호출하면
        //                          NoSuchElementException 오류가 발생한다.
        Post post1 = opPost1.get();

        // post1을 콘솔에 출력한다.
        // Post 클래스에 toString() 메서드가 정의되어 있으면 그 형식대로 출력된다.
        System.out.println("post1 : " + post1);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // @Transactional : 트랜잭션 적용 (work1과 동일한 개념)
    //                  이 메서드는 의도적으로 예외를 던져서 '롤백'을 시연하기 위한 코드.
    // ─────────────────────────────────────────────────────────────────────────
    @Transactional
    void work3() {

        // ID=1인 게시글을 DB에서 찾아 꺼낸다. (work2와 동일한 방식)
        Optional<Post> opPost1 = postService.findById(1);
        Post post1 = opPost1.get();

        // postService.modify(...) : 게시글의 제목과 내용을 수정한다.
        // 이 시점에 DB에 수정이 예약되지만, 아직 '커밋(최종 저장)'은 되지 않았다.
        // 트랜잭션이 끝날 때 한꺼번에 저장되기 때문이다.
        postService.modify(post1, "제목 1 수정", "내용1 수정");

        // if (true) : 항상 참인 조건. 즉 이 블록은 반드시 실행된다.
        // throw new RuntimeException(...) : 강제로 예외(오류)를 발생시킨다.
        // ★ 핵심 ★ : @Transactional은 예외가 발생하면 이 메서드 안의 모든 DB 변경을 롤백한다.
        //             즉, 바로 위의 modify() 수정 내용도 취소되어 DB에 반영되지 않는다.
        //             이 코드는 "트랜잭션 롤백이 실제로 작동하는지" 확인하기 위한 실습용 코드이다.
        if (true) throw new RuntimeException("work3에서 예외 발생");

        // ⚠ 아래 두 줄은 위에서 예외가 던져지기 때문에 절대 실행되지 않는 코드(데드 코드)이다.
        //   롤백 시연을 위해 남겨진 코드로, 실제로는 동작하지 않는다.
        Optional<Post> opPost2 = postService.findById(2);
        Post post2 = opPost2.get();

        postService.modify(post2, "제목 2 수정", "내용 2 수정");
    }
}