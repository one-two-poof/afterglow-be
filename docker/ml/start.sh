set -e

# 백엔드(JJWT)는 키 길이에 따라 서명 알고리즘을 고른다. ML도 같은 규칙으로 맞춘다.
ALGORITHM=$(python -c 'import os; n=len(os.environ["SECRET_KEY"].encode()); print("HS512" if n>=64 else "HS384" if n>=48 else "HS256")')
export ALGORITHM

# 백엔드가 제거한 옛 컬럼을 ML ORM 모델은 아직 SELECT한다(값은 쓰지 않음). 새 DB에는 없어서
# 추천이 500으로 실패하므로 빈 컬럼만 만들어 둔다. afterglow-ml의 app/models/place.py,
# start_location.py에서 해당 컬럼을 지우면 이 블록도 삭제한다.
python - <<'PY'
from sqlalchemy import text
from app.config.database import engine

with engine.begin() as conn:
    for table in ("attractions", "hospitals_accommodations"):
        for column in ("primary_type", "collection_types", "category_group_code",
                       "category_group_name", "road_address_name"):
            conn.execute(text(f"ALTER TABLE {table} ADD COLUMN IF NOT EXISTS {column} VARCHAR"))
PY

exec uvicorn app.model_server:app --host 0.0.0.0 --port 8000
