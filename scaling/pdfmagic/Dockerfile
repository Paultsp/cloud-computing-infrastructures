FROM python:3.10-bookworm

WORKDIR /app
RUN pip install web.py
RUN pip install delegator.py
RUN apt-get update && apt-get install -y imagemagick

RUN sed -i 's|<policy domain="coder" rights="none" pattern="PDF" />|<policy domain="coder" rights="read\|write" pattern="PDF" />|' /etc/ImageMagick-6/policy.xml
ADD pdfmagic.py /app

EXPOSE 8080
STOPSIGNAL SIGINT

CMD ["python","pdfmagic.py"]