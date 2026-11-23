# TS-002: contextLoads가 로컬 PostgreSQL에 연결해 실패한 원인과 대응

- 상태: `Testcontainers 적용 완료` · `전체 테스트 재검증 대기`

## 문제 상황

2026년 10월 19일 전체 테스트 보고서에서 Repository, Service와 동시성 테스트는 통과했지만 `CouponRushApplicationTests.contextLoads()`는 애플리케이션 컨텍스트를 초기화하지 못했습니다. 보고서에는 다음 연결 오류가 남았습니다.

```text
Unable to obtain connection from database:
Connection to localhost:5432 refused.
```

여러 통합 테스트에서 이미 Testcontainers를 사용하고 있었기 때문에, 실패한 테스트가 어느 데이터베이스에 연결하려 했는지부터 확인했습니다. 전체 실행 범위와 저장된 결과는 [테스트 검증 기록](../testing.md)에 정리했습니다.

## 원인 분석

당시 `CouponRushApplicationTests`는 컨테이너 연결 설정 없이 `@SpringBootTest`로 컨텍스트를 띄웠습니다. Flyway는 애플리케이션 기본 주소인 `jdbc:postgresql://localhost:5432/coupon_rush`에 연결을 시도했습니다.

`CouponConcurrencyTest` 등은 각 테스트 클래스에서 PostgreSQL 컨테이너를 선언하고 `@ServiceConnection`으로 해당 테스트의 컨텍스트에 접속 정보를 전달했습니다.

실패한 실행에서는 Flyway가 마이그레이션을 준비하는 과정에서 로컬 PostgreSQL 연결이 거절되었습니다. 이 보고서의 직접적인 실패 지점은 애플리케이션 초기화 중의 DB 연결이며, 쿠폰 발급이나 Redis 락 동작을 실행하기 전입니다.

## 대응과 검증

2026년 11월 10일 커밋 `673b849`에서 `CouponRushApplicationTests`에 PostgreSQL 16 Testcontainer를 추가했습니다. `@ServiceConnection`이 컨테이너의 접속 정보를 Spring Boot에 전달해 Flyway와 JPA가 테스트 컨테이너에 연결합니다.

같은 날 17:12 KST에 기록된 테스트 XML에서 `postgres:16` 컨테이너가 시작되고 Flyway가 컨테이너에 할당된 포트로 연결한 뒤 `contextLoads()`가 통과한 것을 확인했습니다.

이 테스트만 다시 확인하려면 Docker를 실행한 뒤 다음 명령을 사용합니다.

```bash
./gradlew test --rerun-tasks \
  --tests 'dev.portfolio.couponrush.CouponRushApplicationTests'
```

## 배운 점

테스트 메서드가 비어 있어도 `@SpringBootTest`가 애플리케이션을 시작하면서 데이터베이스 연결을 요구할 수 있습니다. Testcontainers 의존성을 추가했는지뿐 아니라 각 테스트에 실제로 어떤 접속 정보가 적용되는지 확인해야 한다는 점을 배웠습니다.

또한 `Failed to load ApplicationContext`라는 바깥쪽 오류만으로 원인을 판단하기 어렵습니다. 예외의 원인을 따라가 연결 대상과 실패 지점을 확인하면 비즈니스 로직의 문제와 테스트 환경의 문제를 구분할 수 있습니다.

## 남은 과제

Docker를 실행하고 별도의 로컬 PostgreSQL을 띄우지 않은 상태에서 현재 브랜치의 전체 테스트를 재실행한 뒤 [테스트 검증 기록](../testing.md)에 결과를 남깁니다.

## 관련 코드와 테스트

- [CouponRushApplicationTests: 컨텍스트 로딩 및 PostgreSQL 컨테이너 설정](../../src/test/java/dev/portfolio/couponrush/CouponRushApplicationTests.java)
- [CouponConcurrencyTest: PostgreSQL 컨테이너 연결 설정](../../src/test/java/dev/portfolio/couponrush/domain/coupon/service/CouponConcurrencyTest.java)
- [application.properties: 기본 데이터베이스 주소와 Flyway 설정](../../src/main/resources/application.properties)
- [docker-compose.yml: 로컬 PostgreSQL 서비스](../../docker-compose.yml)
- [ADR-001: PostgreSQL과 Flyway 사용](../adr/001-use-postgresql-and-flyway.md)
- [프로젝트 README: 실행 방법과 테스트 안내](../../README.md)
