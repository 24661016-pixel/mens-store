-- CHI DOC: bao cao ton kho MENS STORE, khong thay doi du lieu.
SELECT p.san_pham_id AS id,p.ma_san_pham AS ma,p.ten_san_pham AS ten,p.so_luong_ton AS tong_dang_luu,
MAX(IF(s.size_code='S',s.quantity,NULL)) AS S,
MAX(IF(s.size_code='M',s.quantity,NULL)) AS M,
MAX(IF(s.size_code='L',s.quantity,NULL)) AS L,
MAX(IF(s.size_code='XL',s.quantity,NULL)) AS XL,
MAX(IF(s.size_code='XXL',s.quantity,NULL)) AS XXL,
MAX(IF(s.size_code='28',s.quantity,NULL)) AS size_28,
MAX(IF(s.size_code='29',s.quantity,NULL)) AS size_29,
MAX(IF(s.size_code='30',s.quantity,NULL)) AS size_30,
MAX(IF(s.size_code='31',s.quantity,NULL)) AS size_31,
MAX(IF(s.size_code='32',s.quantity,NULL)) AS size_32,
MAX(IF(s.size_code='33',s.quantity,NULL)) AS size_33,
MAX(IF(s.size_code='34',s.quantity,NULL)) AS size_34,
MAX(IF(s.size_code='36',s.quantity,NULL)) AS size_36,
MAX(IF(s.size_code='THEO_MAU',s.quantity,NULL)) AS theo_mau,
IF(COUNT(s.size_code)=0,NULL,COALESCE(SUM(s.quantity),0)) AS tong_size,
CASE WHEN COUNT(s.size_code)=0 THEN 'CHUA_PHAN_BO'
 WHEN p.so_luong_ton=COALESCE(SUM(s.quantity),0) THEN 'KHOP'
 ELSE 'LECH_KHO' END AS tinh_trang
FROM san_pham AS p
LEFT JOIN mens_size_stock AS s ON s.san_pham_id=p.san_pham_id
GROUP BY p.san_pham_id,p.ma_san_pham,p.ten_san_pham,p.so_luong_ton
ORDER BY p.san_pham_id;