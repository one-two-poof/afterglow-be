# afterglow-ml(FastAPI). 소스는 compose의 additional_contexts(ml-src)로 GitHub에서 받는다.
FROM python:3.12-slim
WORKDIR /srv
COPY --from=ml-src requirements.txt ./
# uvicorn과 PostgreSQL 드라이버는 ML 저장소 requirements.txt에 없어 여기서 추가한다.
RUN pip install --no-cache-dir -r requirements.txt uvicorn==0.34.0 psycopg2-binary==2.9.10
COPY --from=ml-src app ./app
COPY start.sh /start.sh
USER 1000
EXPOSE 8000
CMD ["sh", "/start.sh"]
