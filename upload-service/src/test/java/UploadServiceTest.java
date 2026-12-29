
import com.sashurman.common.exception.InvalidVideoException;
import com.sashurman.uploadservice.DTO.VideoUploadRequest;
import com.sashurman.uploadservice.DTO.event.VideoUploadedEvent;
import com.sashurman.uploadservice.entity.Video;
import com.sashurman.uploadservice.repository.VideoRepository;
import com.sashurman.uploadservice.service.UploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UploadServiceTest {

    @Mock
    private S3Client s3Client;

    @Mock
    private VideoRepository videoRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private UploadService uploadService;

    private static final String BUCKET = "test-raw-bucket";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final VideoUploadRequest REQUEST = new VideoUploadRequest("My video", "description");

    @BeforeEach
    void setUp() {
        // @Value не подставляется в юнит-тестах — задаём вручную
        ReflectionTestUtils.setField(uploadService, "bucketName", BUCKET);
    }

    // ---------- helpers ----------

    private MockMultipartFile validMp4() {
        return new MockMultipartFile(
                "file", "video.mp4", "video/mp4", "video-bytes".getBytes());
    }

    // ---------- validation ----------

    @Test
    void uploadVideo_whenFileEmpty_throwsInvalidVideoException() {
        MockMultipartFile empty = new MockMultipartFile(
                "file", "empty.mp4", "video/mp4", new byte[0]);

        assertThatThrownBy(() -> uploadService.uploadVideo(empty, REQUEST, USER_ID))
                .isInstanceOf(InvalidVideoException.class);

        verifyNoInteractions(videoRepository, s3Client, eventPublisher);
    }

    @Test
    void uploadVideo_whenFileTooBig_throwsInvalidVideoExceptionWithMessage() {
        // 500MB + 1 байт — не держим в памяти реально, используем mock
        MockMultipartFile huge = mock(MockMultipartFile.class);
        when(huge.isEmpty()).thenReturn(false);
        when(huge.getSize()).thenReturn(500L * 1024 * 1024 + 1);
        when(huge.getContentType()).thenReturn("video/mp4");

        assertThatThrownBy(() -> uploadService.uploadVideo(huge, REQUEST, USER_ID))
                .isInstanceOf(InvalidVideoException.class)
                .hasMessageContaining("File too big");

        verifyNoInteractions(videoRepository, s3Client, eventPublisher);
    }

    @Test
    void uploadVideo_whenFormatNotAllowed_throwsInvalidVideoException() {
        MockMultipartFile avi = new MockMultipartFile(
                "file", "video.avi", "video/x-msvideo", "bytes".getBytes());

        assertThatThrownBy(() -> uploadService.uploadVideo(avi, REQUEST, USER_ID))
                .isInstanceOf(InvalidVideoException.class)
                .hasMessageContaining("Not supported format");

        verifyNoInteractions(videoRepository, s3Client, eventPublisher);
    }

    @Test
    void uploadVideo_whenContentTypeNull_throwsInvalidVideoException() {
        MockMultipartFile noType = new MockMultipartFile(
                "file", "video.mp4", null, "bytes".getBytes());

        assertThatThrownBy(() -> uploadService.uploadVideo(noType, REQUEST, USER_ID))
                .isInstanceOf(InvalidVideoException.class);

        verifyNoInteractions(videoRepository, s3Client, eventPublisher);
    }

    // ---------- happy path ----------

    @Test
    void uploadVideo_whenValid_savesVideoUploadsToS3AndPublishesEvent() {
        MockMultipartFile file = validMp4();
        when(videoRepository.save(any(Video.class))).thenAnswer(inv -> inv.getArgument(0));

        uploadService.uploadVideo(file, REQUEST, USER_ID);

        // 1. Видео сохранено дважды (до и после S3), путь проставлен
        ArgumentCaptor<Video> videoCaptor = ArgumentCaptor.forClass(Video.class);
        verify(videoRepository, times(2)).save(videoCaptor.capture());
        Video saved = videoCaptor.getAllValues().get(1);
        assertThat(saved.getOriginalPath())
                .matches("raw/" + USER_ID + "/" + saved.getId() + "/original\\.mp4");
        assertThat(saved.getTitle()).isEqualTo("My video");
        assertThat(saved.getFormat()).isEqualTo("video/mp4");

        // 2. S3 putObject вызван с правильным bucket и key
        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(putCaptor.capture(), any(RequestBody.class));
        PutObjectRequest put = putCaptor.getValue();
        assertThat(put.bucket()).isEqualTo(BUCKET);
        assertThat(put.key()).isEqualTo(saved.getOriginalPath());

        // 3. Событие опубликовано с корректными полями
        ArgumentCaptor<VideoUploadedEvent> eventCaptor =
                ArgumentCaptor.forClass(VideoUploadedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        VideoUploadedEvent event = eventCaptor.getValue();
        assertThat(event.videoId()).isEqualTo(saved.getId());
        assertThat(event.eventType()).isEqualTo("video.uploaded");
        assertThat(event.userId()).isEqualTo(USER_ID);
        assertThat(event.originalPath()).isEqualTo(saved.getOriginalPath());
        assertThat(event.format()).isEqualTo("video/mp4");
        assertThat(event.eventId()).isNotNull();
    }

    @Test
    void uploadVideo_quicktimeContentType_mapsExtensionToMov() {
        MockMultipartFile mov = new MockMultipartFile(
                "file", "video.mov", "video/quicktime", "bytes".getBytes());
        when(videoRepository.save(any(Video.class))).thenAnswer(inv -> inv.getArgument(0));

        uploadService.uploadVideo(mov, REQUEST, USER_ID);

        ArgumentCaptor<Video> captor = ArgumentCaptor.forClass(Video.class);
        verify(videoRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(1).getOriginalPath()).endsWith("/original.mov");
    }

    @Test
    void uploadVideo_webmContentType_keepsWebmExtension() {
        MockMultipartFile webm = new MockMultipartFile(
                "file", "video.webm", "video/webm", "bytes".getBytes());
        when(videoRepository.save(any(Video.class))).thenAnswer(inv -> inv.getArgument(0));

        uploadService.uploadVideo(webm, REQUEST, USER_ID);

        ArgumentCaptor<Video> captor = ArgumentCaptor.forClass(Video.class);
        verify(videoRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(1).getOriginalPath()).endsWith("/original.webm");
    }

    // ---------- error path ----------

    @Test
    void uploadVideo_whenGetInputStreamThrowsIOException_throwsInvalidVideoException() throws IOException {
        MockMultipartFile file = mock(MockMultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(1024L);
        when(file.getContentType()).thenReturn("video/mp4");
        when(file.getInputStream()).thenThrow(new IOException("boom"));
        when(videoRepository.save(any(Video.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> uploadService.uploadVideo(file, REQUEST, USER_ID))
                .isInstanceOf(InvalidVideoException.class);

        // S3 не вызывался, событие не публиковалось
        verifyNoInteractions(s3Client, eventPublisher);
        // Первый save (до S3) всё же произошёл
        verify(videoRepository, times(1)).save(any(Video.class));
    }
}